package dev.swiftboot.early;

import java.io.File;
import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import java.util.jar.JarFile;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import jdk.internal.loader.Resource;
import jdk.internal.loader.URLClassPath;

/**
 * Java searches all jars of a class path one after the other, and only one thread can do that at a time. Fabric has a jar
 * for every mod and looks for each class twice. This remembers which jars have files in a folder and only asks those.
 */
final class IndexedClassPath extends URLClassPath {
    private static final String VERSIONS = "META-INF/versions/";
    private static final Handles JAVA = new Handles();

    /**
     * @param folders positions of the jars with files in each folder, in the order of the class path
     * @param always positions of the jars that have to be asked for everything
     * @param additions how often something was added to the class path before this was made
     */
    private record Index(Object[] jars, Map<String, int[]> folders, int[] always, int additions) {
        int[] positions(String file) {
            int[] found = folders.get(folderOf(file));
            if (found == null || always.length == 0) {
                return found == null ? always : found;
            }
            return IntStream.concat(Arrays.stream(found), Arrays.stream(always)).sorted().distinct().toArray();
        }
    }

    private final URLClassPath original;
    private volatile Index index;
    private final AtomicInteger additions = new AtomicInteger();

    IndexedClassPath(URLClassPath original) {
        super(new URL[0], null);
        this.original = original;
    }

    /** Doesn't get faster before {@link #update}. */
    static IndexedClassPath install(URLClassLoader loader) throws ReflectiveOperationException {
        URLClassPath path = (URLClassPath) TrustedLookup.get().findVarHandle(URLClassLoader.class, "ucp", URLClassPath.class).get(loader);
        IndexedClassPath indexed = new IndexedClassPath(path);
        TrustedLookup.replace(loader, URLClassLoader.class.getDeclaredField("ucp"), indexed);
        return indexed;
    }

    /** Adds the jars that aren't in the index yet. Reads their lists of files on several threads. */
    synchronized void update(int threads) throws IOException {
        Index before = index;
        int added = additions.get();
        if (before != null && isComplete(before)) {
            return;
        }
        int known = before == null ? 0 : before.jars.length;
        List<Object> jars = new ArrayList<>(before == null ? List.of() : Arrays.asList(before.jars));
        List<Integer> always = new ArrayList<>(before == null ? List.of() : Arrays.stream(before.always).boxed().toList());
        // Java keeps the list of files of an open jar, so opening it again is quick
        List<JarFile> opened = Collections.synchronizedList(new ArrayList<>());
        try {
            URL[] files = original.getURLs();
            inParallel(threads, files.length - Math.min(known, files.length), i -> open(files[files.length - 1 - i], opened));
            for (Object jar; (jar = JAVA.jar(original, jars.size())) != null; ) {
                if (!JAVA.isJar(jar) || JAVA.pointsToOthers(jar)) {
                    always.add(jars.size());
                }
                jars.add(jar);
            }
            Map<Integer, Set<String>> folders = new ConcurrentHashMap<>();
            inParallel(threads, jars.size() - known, i -> folders.put(known + i, JAVA.isJar(jars.get(known + i)) ? foldersOf(JAVA.names(jars.get(known + i))) : Set.of()));
            Map<String, int[]> positions = new HashMap<>(before == null ? Map.of() : before.folders);
            for (int jar = known; jar < jars.size(); jar++) {
                int position = jar;
                folders.get(jar).forEach(folder -> positions.merge(folder, new int[] {position}, IndexedClassPath::append));
            }
            index = new Index(jars.toArray(), positions, always.stream().mapToInt(Integer::intValue).toArray(), added);
        } finally {
            for (JarFile jar : opened) {
                jar.close();
            }
        }
    }

    private boolean isComplete(Index index) {
        return index.additions == additions.get();
    }

    private static int[] append(int[] positions, int[] added) {
        int[] all = Arrays.copyOf(positions, positions.length + 1);
        all[positions.length] = added[0];
        return all;
    }

    private static void open(URL url, List<JarFile> opened) {
        try {
            opened.add(new JarFile(new File(url.toURI()), true, ZipFile.OPEN_READ, JarFile.runtimeVersion()));
        } catch (Exception e) {
            // Java skips it too, or can't be faster with it
        }
    }

    private static void inParallel(int threads, int count, IntConsumer work) {
        Workers workers = new Workers("swiftboot-class-path", threads);
        CompletableFuture.allOf(IntStream.range(0, count).mapToObj(i -> CompletableFuture.runAsync(() -> work.accept(i), workers))
            .toArray(CompletableFuture[]::new)).join();
    }

    /** Both the folder a file is in and, because Java finds folders with and without the slash at the end, its parent. */
    private static Set<String> foldersOf(Stream<String> files) {
        Set<String> folders = ConcurrentHashMap.newKeySet();
        files.forEach(file -> {
            String name = file;
            if (file.startsWith(VERSIONS)) {
                folders.add(folderOf(file));
                // a file for newer Java versions is found under its normal name
                name = file.substring(file.indexOf('/', VERSIONS.length()) + 1);
            }
            folders.add(folderOf(name));
            if (name.endsWith("/")) {
                folders.add(folderOf(name.substring(0, name.length() - 1)));
            }
        });
        return folders;
    }

    private static String folderOf(String file) {
        return file.substring(0, Math.max(0, file.lastIndexOf('/')));
    }

    @Override
    public URL findResource(String name, boolean check) {
        Index current = index;
        if (current == null) {
            return original.findResource(name, check);
        }
        for (int position : current.positions(name)) {
            URL found = JAVA.find(current.jars[position], name, check);
            if (found != null) {
                return found;
            }
        }
        if (!isComplete(current)) {
            Object jar;
            for (int i = current.jars.length; (jar = JAVA.jar(original, i)) != null; i++) {
                URL found = JAVA.find(jar, name, check);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Override
    public Enumeration<URL> findResources(String name, boolean check) {
        Index current = index;
        if (current == null || !isComplete(current)) {
            return original.findResources(name, check);
        }
        return Collections.enumeration(Arrays.stream(current.positions(name))
            .mapToObj(position -> JAVA.find(current.jars[position], name, check)).filter(Objects::nonNull).toList());
    }

    @Override
    public Resource getResource(String name, boolean check) {
        return original.getResource(name, check);
    }

    @Override
    public Enumeration<Resource> getResources(String name, boolean check) {
        return original.getResources(name, check);
    }

    @Override
    public void addURL(URL url) {
        original.addURL(url);
        additions.incrementAndGet();
    }

    @Override
    public void addFile(String file) {
        original.addFile(file);
        additions.incrementAndGet();
    }

    @Override
    public URL[] getURLs() {
        return original.getURLs();
    }

    @Override
    public List<IOException> closeLoaders() {
        index = null;
        return original.closeLoaders();
    }

    /** What Java's class path keeps to itself. */
    private static final class Handles {
        private final Class<?> jarType;
        private final MethodHandle jar;
        private final MethodHandle find;
        private final MethodHandle file;
        private final MethodHandle names;
        // null since Java 18
        private final MethodHandle contentList;

        Handles() {
            try {
                Class<?> type = Class.forName("jdk.internal.loader.URLClassPath$Loader");
                jarType = Class.forName("jdk.internal.loader.URLClassPath$JarLoader");
                var lookup = TrustedLookup.get();
                jar = lookup.findVirtual(URLClassPath.class, "getLoader", MethodType.methodType(type, int.class))
                    .asType(MethodType.methodType(Object.class, URLClassPath.class, int.class));
                find = lookup.findVirtual(type, "findResource", MethodType.methodType(URL.class, String.class, boolean.class))
                    .asType(MethodType.methodType(URL.class, Object.class, String.class, boolean.class));
                file = lookup.findVirtual(jarType, "getJarFile", MethodType.methodType(JarFile.class))
                    .asType(MethodType.methodType(JarFile.class, Object.class));
                names = lookup.findVirtual(ZipFile.class, "entryNameStream", MethodType.methodType(Stream.class));
                contentList = Runtime.version().feature() > 17 ? null
                    : lookup.findVirtual(jarType, "getIndex", MethodType.methodType(Class.forName("jdk.internal.util.jar.JarIndex")))
                        .asType(MethodType.methodType(Object.class, Object.class));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        /** Null after the last one. */
        Object jar(URLClassPath path, int position) {
            try {
                return (Object) jar.invokeExact(path, position);
            } catch (Throwable e) {
                throw unexpected(e);
            }
        }

        URL find(Object jar, String name, boolean check) {
            try {
                return (URL) find.invokeExact(jar, name, check);
            } catch (Throwable e) {
                throw unexpected(e);
            }
        }

        // folders and what mods add with an address of their own have no list of files
        boolean isJar(Object jar) {
            return jarType.isInstance(jar);
        }

        // through its INDEX.LIST
        boolean pointsToOthers(Object jar) {
            try {
                return contentList != null && (Object) contentList.invokeExact(jar) != null;
            } catch (Throwable e) {
                throw unexpected(e);
            }
        }

        @SuppressWarnings("unchecked")
        Stream<String> names(Object jar) {
            try {
                return (Stream<String>) names.invoke((JarFile) file.invokeExact(jar));
            } catch (Throwable e) {
                throw unexpected(e);
            }
        }

        private static RuntimeException unexpected(Throwable e) {
            if (e instanceof Error error) {
                throw error;
            }
            return e instanceof RuntimeException known ? known : new IllegalStateException(e);
        }
    }
}
