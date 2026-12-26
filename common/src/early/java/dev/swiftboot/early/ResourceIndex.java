package dev.swiftboot.early;

import cpw.mods.jarhandling.SecureJar;
import cpw.mods.niofs.union.UnionFileSystem;
import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Stream;

/** Index of which mods have which folders, so a resource is only looked up in mods that can have it. */
final class ResourceIndex implements BiFunction<Collection<?>, String, Collection<?>> {
    // almost every mod has these, so also index the next folder level
    private static final Set<String> SHARED = Set.of("META-INF", "assets", "data");
    private static final String FORGE_MOD_FILTER = "net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider$$Lambda";

    private final Map<Collection<?>, Index> indexes = new IdentityHashMap<>();
    private final MethodHandle jarOfModule;
    private final MethodHandle versionedNames;
    private final MethodHandle openedFiles;

    ResourceIndex() throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = TrustedLookup.get();
        Class<?> module = type("cpw.mods.cl.JarModuleFinder$JarModuleReference");
        Class<?> data = type("cpw.mods.jarhandling.impl.Jar$JarModuleDataProvider");
        Class<?> jar = type("cpw.mods.jarhandling.impl.Jar");
        MethodHandle dataOfModule = lookup.findGetter(module, "jar", SecureJar.ModuleDataProvider.class);
        jarOfModule = MethodHandles
            .filterReturnValue(dataOfModule.asType(MethodType.methodType(data, module)), lookup.findGetter(data, "jar", jar))
            .asType(MethodType.methodType(SecureJar.class, Object.class));
        versionedNames = versionedNames(lookup, jar).asType(MethodType.methodType(Map.class, SecureJar.class));
        openedFiles = openedFiles(lookup);
    }

    // names under META-INF/versions, without that prefix
    private static MethodHandle versionedNames(MethodHandles.Lookup lookup, Class<?> jar) throws ReflectiveOperationException {
        try {
            return lookup.findGetter(jar, "nameOverrides", Map.class);
        } catch (NoSuchFieldException e) {
            Class<?> contents = type("cpw.mods.jarhandling.impl.JarContentsImpl");
            return MethodHandles.filterReturnValue(
                lookup.findGetter(jar, "contents", contents), lookup.findGetter(contents, "nameOverrides", Map.class));
        }
    }

    // the paths a union file system opened as zips (everything but folders); null if this version has no such field
    private static MethodHandle openedFiles(MethodHandles.Lookup lookup) throws IllegalAccessException {
        try {
            return lookup.findGetter(UnionFileSystem.class, "embeddedFileSystems", Map.class)
                .asType(MethodType.methodType(Map.class, UnionFileSystem.class));
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name, false, SecureJar.class.getClassLoader());
    }

    /** The modules that might have the file, same order. A class loader's modules never change. */
    @Override
    public Collection<?> apply(Collection<?> modules, String name) {
        if (!isPlain(name)) {
            return modules;
        }
        Index index;
        synchronized (indexes) {
            index = indexes.computeIfAbsent(modules, Index::new);
        }
        return index.modulesFor(name);
    }

    // names like a/../b can resolve to a different folder
    private static boolean isPlain(String name) {
        String framed = "/" + name + "/";
        return !framed.contains("//") && !framed.contains("/./") && !framed.contains("/../") && name.indexOf('\\') < 0;
    }

    private static String folder(String name) {
        int slash = name.indexOf('/');
        if (slash < 0 || !SHARED.contains(name.substring(0, slash))) {
            return slash < 0 ? name : name.substring(0, slash);
        }
        int next = name.indexOf('/', slash + 1);
        return next < 0 ? name : name.substring(0, next);
    }

    private final class Index {
        private final List<Object> modules;
        private final Map<String, BitSet> byFolder = new HashMap<>();
        // modules that are always included
        private final BitSet unindexed = new BitSet();

        Index(Collection<?> modules) {
            this.modules = List.copyOf(modules);
            for (int i = 0; i < this.modules.size(); i++) {
                try {
                    if (!add(i, (SecureJar) jarOfModule.invokeExact(this.modules.get(i)))) {
                        unindexed.set(i);
                    }
                } catch (Throwable e) {
                    unindexed.set(i);
                }
            }
        }

        // false for folders, whose files can change, and for jars that filter out some files
        private boolean add(int module, SecureJar jar) throws Throwable {
            Path root = jar.getRootPath();
            UnionFileSystem files = (UnionFileSystem) root.getFileSystem();
            Object filter = files.getFilesystemFilter();
            if (filter != null && !filter.getClass().getName().startsWith(FORGE_MOD_FILTER) || !isFile(files, jar.getPrimaryPath())) {
                return false;
            }
            for (String name : names(root)) {
                put(name, module);
                if (SHARED.contains(name) && Files.isDirectory(root.resolve(name))) {
                    for (String child : names(root.resolve(name))) {
                        put(name + "/" + child, module);
                    }
                }
            }
            for (Object name : ((Map<?, ?>) versionedNames.invokeExact(jar)).keySet()) {
                put(folder(name.toString()), module);
            }
            return true;
        }

        // Files.isRegularFile is slow when called for every mod
        private boolean isFile(UnionFileSystem files, Path path) throws Throwable {
            return openedFiles == null ? Files.isRegularFile(path) : ((Map<?, ?>) openedFiles.invokeExact(files)).containsKey(path);
        }

        private static List<String> names(Path folder) throws IOException {
            try (Stream<Path> entries = Files.list(folder)) {
                return entries.map(entry -> entry.getFileName().toString())
                    .map(name -> name.endsWith("/") ? name.substring(0, name.length() - 1) : name).toList();
            }
        }

        private void put(String folder, int module) {
            byFolder.computeIfAbsent(folder, key -> new BitSet()).set(module);
        }

        Collection<?> modulesFor(String name) {
            BitSet found = (BitSet) unindexed.clone();
            found.or(byFolder.getOrDefault(folder(name), unindexed));
            List<Object> result = new ArrayList<>(found.cardinality());
            found.stream().forEach(module -> result.add(modules.get(module)));
            return result;
        }
    }
}
