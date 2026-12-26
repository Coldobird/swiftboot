package dev.swiftboot.early;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Set;

/**
 * Packages of a mod that is a folder on disk, e.g. TaCZ gun packs. walkFileTree already gets the attributes with the
 * names, so no extra stat per file.
 */
final class FolderPackages extends SimpleFileVisitor<Path> {
    private final Path root;
    private final Set<String> found;
    private boolean linked;

    private FolderPackages(Path root, Set<String> found) {
        this.root = root;
        this.found = found;
    }

    /** False if there are links or unreadable files. SecureJarHandler has its own rules for those. */
    static boolean add(Path folder, Set<String> found) {
        FolderPackages visitor = new FolderPackages(folder, found);
        try {
            Files.walkFileTree(folder, visitor);
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return !visitor.linked;
    }

    @Override
    public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
        if (attributes.isSymbolicLink() || attributes.isOther()) {
            linked = true;
            return FileVisitResult.TERMINATE;
        }
        if (attributes.isRegularFile() && file.getFileName().toString().endsWith(".class")) {
            Path folder = root.relativize(file).getParent();
            if (folder != null && !folder.getName(0).toString().equals("META-INF")) {
                found.add(folder.toString().replace(folder.getFileSystem().getSeparator(), "."));
            }
        }
        return FileVisitResult.CONTINUE;
    }
}
