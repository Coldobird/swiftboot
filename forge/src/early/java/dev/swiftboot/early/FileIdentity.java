package dev.swiftboot.early;

import cpw.mods.niofs.union.UnionFileSystem;
import cpw.mods.niofs.union.UnionPath;
import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.StringJoiner;
import net.minecraftforge.jarjar.nio.pathfs.PathPath;

/** Names the files a jar is made of, so caches notice when one changes. */
final class FileIdentity {
    private final MethodHandle basePaths;
    private final Path temporary = Path.of(System.getProperty("java.io.tmpdir"));

    FileIdentity() {
        try {
            basePaths = TrustedLookup.get().findGetter(UnionFileSystem.class, "basepaths", List.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Null if it isn't built from plain jars, or uses files created for this launch. */
    String of(UnionFileSystem jar) throws IOException {
        // Forge's own filters only depend on its version and the files
        if (jar.getFilesystemFilter() != null && !jar.getFilesystemFilter().getClass().getName().startsWith("net.minecraftforge.fml.")) {
            return null;
        }
        StringJoiner identity = new StringJoiner(" + ");
        for (Path base : basePaths(jar)) {
            String part = of(base);
            if (part == null) {
                return null;
            }
            identity.add(part);
        }
        return identity.toString();
    }

    private String of(Path file) throws IOException {
        if (file.getFileSystem() == FileSystems.getDefault()) {
            BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
            return attributes.isRegularFile() && !file.startsWith(temporary)
                ? file + "|" + attributes.size() + "|" + attributes.lastModifiedTime().toMillis() : null;
        }
        if (file instanceof PathPath nested && nested.equals(nested.getRoot())) {
            return of(nested.getFileSystem().getTarget());
        }
        if (file instanceof UnionPath inner) {
            String outer = of(inner.getFileSystem());
            return outer == null ? null : outer + "!" + inner;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private List<Path> basePaths(UnionFileSystem jar) {
        try {
            return (List<Path>) basePaths.invoke(jar);
        } catch (Throwable error) {
            throw new IllegalStateException(error);
        }
    }
}
