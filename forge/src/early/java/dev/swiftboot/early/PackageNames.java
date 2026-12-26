package dev.swiftboot.early;

import cpw.mods.jarhandling.SecureJar;
import cpw.mods.niofs.union.UnionFileSystem;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gets a jar's packages from the entry table the JDK keeps for open zips. SecureJarHandler walks all folders and
 * stats every file. See {@link FolderPackages} for mods that are folders.
 */
final class PackageNames {
    private static final String CLASS = ".class";
    private static final String METADATA = "META-INF/";
    private static final String MOD_PROVIDER = "net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider$$Lambda";

    private final VarHandle packages;
    private final VarHandle basePaths;
    private final VarHandle openZips;
    private final MethodHandle zip;
    private final VarHandle entries;
    private final VarHandle entryName;
    private final MethodHandle isFolder;

    PackageNames() throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = TrustedLookup.get();
        ClassLoader loader = SecureJar.class.getClassLoader();
        packages = lookup.findVarHandle(Class.forName("cpw.mods.jarhandling.impl.Jar", false, loader), "packages", Set.class);
        basePaths = lookup.findVarHandle(UnionFileSystem.class, "basepaths", List.class);
        openZips = lookup.findVarHandle(UnionFileSystem.class, "embeddedFileSystems", Map.class);
        Class<?> openZip = Class.forName(UnionFileSystem.class.getName() + "$EmbeddedFileSystemMetadata", false, loader);
        zip = lookup.findVirtual(openZip, "fs", MethodType.methodType(FileSystem.class));
        Class<?> zipFileSystem = Class.forName("jdk.nio.zipfs.ZipFileSystem");
        Class<?> entry = Class.forName("jdk.nio.zipfs.ZipFileSystem$IndexNode");
        entries = lookup.findVarHandle(zipFileSystem, "inodes", LinkedHashMap.class);
        entryName = lookup.findVarHandle(entry, "name", byte[].class);
        isFolder = lookup.findVirtual(entry, "isDir", MethodType.methodType(boolean.class));
    }

    /** Replaces Jar.getPackages. Null = the jar has to be walked. */
    Object of(Object[] call) throws Throwable {
        Object jar = call[0];
        Object known = packages.getVolatile(jar);
        if (known != null) {
            return known;
        }
        UnionFileSystem files = (UnionFileSystem) ((SecureJar) jar).getRootPath().getFileSystem();
        if (hidesFiles(files.getFilesystemFilter())) {
            return null;
        }
        Set<String> found = new HashSet<>();
        Map<?, ?> zips = (Map<?, ?>) openZips.get(files);
        for (Object path : (List<?>) basePaths.get(files)) {
            Object open = zips.get((Path) path);
            boolean parsed = open == null ? FolderPackages.add((Path) path, found) : addPackages((FileSystem) zip.invoke(open), found);
            if (!parsed) {
                return null;
            }
        }
        packages.setVolatile(jar, found);
        return found;
    }

    Object folderOf(Object[] call) {
        Path path = (Path) call[0];
        if (!(path.getFileSystem() instanceof UnionFileSystem files) || hidesFiles(files.getFilesystemFilter())) {
            return null;
        }
        List<?> paths = (List<?>) basePaths.get(files);
        if (paths.size() != 1 || !Files.isDirectory((Path) paths.get(0))) {
            return null;
        }
        Path folder = ((Path) paths.get(0)).resolve(files.getRoot().relativize(path.toAbsolutePath()).toString());
        return Files.isDirectory(folder) ? folder : null;
    }

    // Forge sets an accept-all filter on every mod jar
    private static boolean hidesFiles(Object filter) {
        return filter != null && !filter.getClass().getName().startsWith(MOD_PROVIDER);
    }

    // false if there is a name we can't parse
    private boolean addPackages(FileSystem zip, Set<String> found) throws Throwable {
        byte[] lastFolder = new byte[0];
        for (Object entry : ((Map<?, ?>) entries.get(zip)).values()) {
            byte[] name = (byte[]) entryName.get(entry);
            if (!endsWithClass(name) || (boolean) isFolder.invoke(entry)) {
                continue;
            }
            int end = name.length;
            while (end > 0 && name[end - 1] != '/') {
                end--;
            }
            if (end <= 1 || Arrays.equals(name, 0, end, lastFolder, 0, lastFolder.length)) {
                continue;
            }
            lastFolder = Arrays.copyOf(name, end);
            // names start with a slash
            String folder = new String(name, 1, end - 1, StandardCharsets.UTF_8);
            if (name[0] != '/' || folder.indexOf('\uFFFD') >= 0 || folder.contains("./") || folder.contains("//") || folder.startsWith("/")) {
                return false;
            }
            if (!folder.startsWith(METADATA)) {
                found.add(folder.substring(0, folder.length() - 1).replace('/', '.'));
            }
        }
        return true;
    }

    private static boolean endsWithClass(byte[] name) {
        int start = name.length - CLASS.length();
        for (int i = 0; i < CLASS.length(); i++) {
            if (start < 0 || name[start + i] != CLASS.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
