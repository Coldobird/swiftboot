package dev.swiftboot.game;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/** Distinguishes two builds of a mod with the same version number. */
final class FileStates {
    private FileStates() {
    }

    /** Size and mtime. Empty for a nested mod, the outer file covers it. */
    static String of(Path file) {
        if (file.getFileSystem() != FileSystems.getDefault()) {
            return "";
        }
        try {
            BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
            return attributes.isRegularFile() ? attributes.size() + " " + attributes.lastModifiedTime().toMillis() : "";
        } catch (IOException e) {
            return "";
        }
    }
}
