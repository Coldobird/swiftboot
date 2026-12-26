package dev.swiftboot.early;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.nio.file.FileSystems;
import java.nio.file.Path;

/** Checks if a file exists (disk or zip) without the exception Java 17 throws internally for each missing one. */
final class ExistsCheck {
    private final Class<?> zipPath;
    private final MethodHandle existsInZip;

    ExistsCheck() throws ReflectiveOperationException {
        zipPath = Class.forName("jdk.nio.zipfs.ZipPath");
        existsInZip = TrustedLookup.get().findVirtual(zipPath, "exists", MethodType.methodType(boolean.class))
            .asType(MethodType.methodType(boolean.class, Path.class));
    }

    /** Only false if the file is definitely missing. */
    boolean mayExist(Path path) {
        try {
            if (zipPath.isInstance(path)) {
                return (boolean) existsInZip.invokeExact(path);
            }
            return path.getFileSystem() != FileSystems.getDefault() || path.toFile().exists();
        } catch (Throwable e) {
            return true;
        }
    }
}
