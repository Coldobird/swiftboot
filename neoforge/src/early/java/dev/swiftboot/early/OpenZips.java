package dev.swiftboot.early;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipInputStream;

/** Tracks the zips the mod loader has open so other mods don't have to open them again. */
final class OpenZips {
    // control flow only, no stack trace
    private static final class MissingText extends RuntimeException {
        MissingText(Path jar, String entry, String text) {
            super("no " + text + " in " + entry + " of " + jar, null, false, false);
        }
    }

    private final Map<Path, FileSystem> open = new ConcurrentHashMap<>();
    private volatile boolean finished;

    /** Replaces FileSystems.newFileSystem(Path) in SecureJarHandler. */
    FileSystem open(Path file) throws IOException {
        FileSystem zip = FileSystems.newFileSystem(file);
        if (!finished) {
            open.compute(file, (key, existing) -> existing != null && existing.isOpen() ? existing : zip);
        }
        return zip;
    }

    List<Path> files() {
        return open.keySet().stream().filter(file -> file.getFileSystem() == FileSystems.getDefault()).toList();
    }

    /**
     * Throws if no entry with this name in the jar contains the text. Passes if we can't be sure: jar not open,
     * multi-release entries, or text that could be written with JSON escapes.
     */
    Path requireText(Path jar, String entry, String text) {
        FileSystem zip = open.get(jar);
        if (zip == null || !zip.isOpen() || Files.exists(zip.getPath("META-INF/versions"))) {
            return jar;
        }
        try {
            String content = Files.readString(zip.getPath(entry), StandardCharsets.ISO_8859_1);
            if (content.contains(text) || content.contains("\\u")) {
                return jar;
            }
        } catch (NoSuchFileException e) {
            // throws below
        } catch (IOException e) {
            return jar;
        }
        throw new MissingText(jar, entry, text);
    }

    /** Lists META-INF/jars, the only place Roxy looks, without decompressing the whole jar. */
    ZipInputStream nestedNames(Path jar) throws IOException {
        FileSystem zip = open.get(jar);
        if (zip == null || !zip.isOpen()) {
            return new ZipInputStream(Files.newInputStream(jar));
        }
        Path nested = zip.getPath("META-INF/jars");
        if (Files.notExists(nested)) {
            return new NameStream(List.of());
        }
        try (Stream<Path> files = Files.walk(nested)) {
            return new NameStream(files.map(Path::toString).toList());
        }
    }

    void finish() {
        finished = true;
        open.clear();
    }
}
