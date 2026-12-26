package dev.swiftboot.early;

import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.EnumSet;

/** Reads all config files once in the background. Antivirus is slow the first time each file is opened. */
final class ConfigWarmup extends SimpleFileVisitor<Path> implements Runnable {
    private static final int MAX_DEPTH = 5;
    private static final long MAX_BYTES = 1 << 20;
    private final Path folder;

    ConfigWarmup(Path folder) {
        this.folder = folder;
    }

    @Override
    public void run() {
        try {
            Files.walkFileTree(folder, EnumSet.noneOf(FileVisitOption.class), MAX_DEPTH, this);
        } catch (IOException e) {
            // the mods will report it if it matters
        }
    }

    @Override
    public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
        if (attributes.isRegularFile() && attributes.size() <= MAX_BYTES) {
            try {
                Files.readAllBytes(file);
            } catch (IOException | RuntimeException e) {
                // same here
            }
        }
        return FileVisitResult.CONTINUE;
    }

    @Override
    public FileVisitResult visitFileFailed(Path file, IOException failure) {
        return FileVisitResult.CONTINUE;
    }
}
