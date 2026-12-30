package dev.swiftboot.game.startup;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

/** Lists all files in a folder in Files.walk order without an extra stat per file. */
public final class ListedFiles extends SimpleFileVisitor<Path> {
    private final List<Path> files = new ArrayList<>();

    private ListedFiles() {
    }

    public static List<Path> below(Path folder) throws IOException {
        ListedFiles listed = new ListedFiles();
        Files.walkFileTree(folder, listed);
        return listed.files;
    }

    @Override
    public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
        if (attributes.isRegularFile() || attributes.isSymbolicLink() && Files.isRegularFile(file)) {
            files.add(file);
        }
        return FileVisitResult.CONTINUE;
    }
}
