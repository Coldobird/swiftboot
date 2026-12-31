package dev.swiftboot.early;

import cpw.mods.jarhandling.JarContents;
import cpw.mods.niofs.union.UnionFileSystem;
import cpw.mods.niofs.union.UnionPath;
import dev.swiftboot.agent.Log;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;

/** Lists files in a mod jar from the entry table Java keeps for open zips. Walking the folders is much slower. */
final class JarFiles implements BiFunction<Path, String, List<String>> {
    /** {@code (folder, subfolder) -> files below it}, null if the caller has to walk the folder */
    static final String HOOK = "swiftboot.jarFiles";
    private static final byte[][] NOT_A_JAR = {};
    private static final byte[] CLASS_SUFFIX = ".class".getBytes(StandardCharsets.US_ASCII);
    private static final String META_INF = "META-INF";

    private final VarHandle basePaths;
    private final VarHandle filter;
    private final VarHandle openZips;
    private final MethodHandle zipFileSystem;
    private final Class<?> zipType;
    private final VarHandle nodes;
    private final VarHandle name;
    private final VarHandle folder;
    private final VarHandle packages;
    private final Class<?> contentsType;
    private final VarHandle contentsFiles;
    // sorted entry names per jar, shares the zip's own arrays
    private final Map<UnionFileSystem, byte[][]> sorted = new ConcurrentHashMap<>();

    JarFiles() throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = TrustedLookup.get();
        ClassLoader loader = UnionFileSystem.class.getClassLoader();
        basePaths = lookup.findVarHandle(UnionFileSystem.class, "basepaths", List.class);
        filter = lookup.findVarHandle(UnionFileSystem.class, "pathFilter", UnionFileSystem.class.getMethod("getFilesystemFilter").getReturnType());
        openZips = lookup.findVarHandle(UnionFileSystem.class, "embeddedFileSystems", Map.class);
        Class<?> openZip = Class.forName(UnionFileSystem.class.getName() + "$EmbeddedFileSystemMetadata", false, loader);
        zipFileSystem = lookup.findVirtual(openZip, "fs", MethodType.methodType(FileSystem.class));
        zipType = Class.forName("jdk.nio.zipfs.ZipFileSystem", false, ClassLoader.getPlatformClassLoader());
        Class<?> node = Class.forName("jdk.nio.zipfs.ZipFileSystem$IndexNode", false, ClassLoader.getPlatformClassLoader());
        nodes = lookup.findVarHandle(zipType, "inodes", LinkedHashMap.class);
        name = lookup.findVarHandle(node, "name", byte[].class);
        folder = lookup.findVarHandle(node, "isdir", boolean.class);
        contentsType = Class.forName("cpw.mods.jarhandling.impl.JarContentsImpl", false, loader);
        packages = lookup.findVarHandle(contentsType, "packages", Set.class);
        contentsFiles = lookup.findVarHandle(contentsType, "filesystem", UnionFileSystem.class);
    }

    /** Null on Java or loader versions we don't know. */
    static JarFiles open() {
        try {
            return new JarFiles();
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.problem("Could not index jar files", error);
            return null;
        }
    }

    /**
     * All files below {@code root} whose relative path starts with {@code subfolder}. Null if root isn't a folder in
     * a plain jar.
     */
    @Override
    public List<String> apply(Path root, String subfolder) {
        if (!(root instanceof UnionPath) || !(root.getFileSystem() instanceof UnionFileSystem jar)) {
            return null;
        }
        byte[][] names = sorted.computeIfAbsent(jar, this::sort);
        if (names == NOT_A_JAR) {
            return null;
        }
        String rootPrefix = root.toAbsolutePath().normalize().toString();
        rootPrefix = rootPrefix.endsWith("/") ? rootPrefix : rootPrefix + "/";
        String folderPrefix = subfolder.isEmpty() ? rootPrefix : rootPrefix + subfolder + "/";
        byte[] prefix = folderPrefix.getBytes(StandardCharsets.UTF_8);
        if (prefix.length > 1 && Arrays.binarySearch(names, Arrays.copyOf(prefix, prefix.length - 1), Arrays::compareUnsigned) >= 0) {
            // it's a file, walking it returns the file itself
            return null;
        }
        int first = Arrays.binarySearch(names, prefix, Arrays::compareUnsigned);
        List<String> found = new ArrayList<>();
        int rootLength = rootPrefix.getBytes(StandardCharsets.UTF_8).length;
        for (int i = first < 0 ? -first - 1 : first; i < names.length && startsWith(names[i], prefix); i++) {
            found.add(new String(names[i], rootLength, names[i].length - rootLength, StandardCharsets.UTF_8));
        }
        return found;
    }

    /** Sets the packages so {@link JarContents#getPackages()} doesn't have to walk all folders. */
    void findPackages(JarContents contents) {
        if (!contentsType.isInstance(contents) || packages.get(contents) != null) {
            return;
        }
        UnionFileSystem jar = (UnionFileSystem) contentsFiles.get(contents);
        FileSystem zip = zip(jar);
        if (zip == null) {
            return;
        }
        Set<String> found = new HashSet<>();
        byte[] previous = null;
        for (Object node : ((Map<?, ?>) nodes.get(zip)).keySet()) {
            byte[] file = (byte[]) name.get(node);
            int end = file.length - CLASS_SUFFIX.length;
            if ((boolean) folder.get(node) || end < 1 || !Arrays.equals(file, end, file.length, CLASS_SUFFIX, 0, CLASS_SUFFIX.length)) {
                continue;
            }
            int slash = end;
            while (slash > 0 && file[slash] != '/') {
                slash--;
            }
            // files of a package are almost always next to each other
            if (slash > 1 && (previous == null || !Arrays.equals(previous, 0, previous.length, file, 0, slash))) {
                previous = Arrays.copyOf(file, slash);
                String path = new String(file, 1, slash - 1, StandardCharsets.UTF_8);
                if (!path.equals(META_INF) && !path.startsWith(META_INF + "/")) {
                    found.add(path.replace('/', '.'));
                }
            }
        }
        packages.setVolatile(contents, Set.copyOf(found));
    }

    private static boolean startsWith(byte[] name, byte[] prefix) {
        return name.length >= prefix.length && Arrays.equals(name, 0, prefix.length, prefix, 0, prefix.length);
    }

    private byte[][] sort(UnionFileSystem jar) {
        FileSystem zip = zip(jar);
        if (zip == null) {
            return NOT_A_JAR;
        }
        List<byte[]> names = new ArrayList<>();
        for (Object node : ((Map<?, ?>) nodes.get(zip)).keySet()) {
            if (!(boolean) folder.get(node)) {
                names.add((byte[]) name.get(node));
            }
        }
        byte[][] sorted = names.toArray(NOT_A_JAR);
        Arrays.sort(sorted, Arrays::compareUnsigned);
        return sorted;
    }

    // the single zip behind a jar's file system, null if it filters files or has several
    private FileSystem zip(UnionFileSystem jar) {
        List<?> paths = (List<?>) basePaths.get(jar);
        if (paths.size() != 1 || filter.get(jar) != null) {
            return null;
        }
        Object zip = ((Map<?, ?>) openZips.get(jar)).get(paths.get(0));
        try {
            FileSystem files = zip == null ? null : (FileSystem) zipFileSystem.invoke(zip);
            return zipType.isInstance(files) ? files : null;
        } catch (Throwable error) {
            throw new IllegalStateException(error);
        }
    }
}
