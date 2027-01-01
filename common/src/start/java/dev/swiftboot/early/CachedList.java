package dev.swiftboot.early;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;

/** One item per line, only valid for the same set of mods. */
public final class CachedList {
    /** Describes the installed mods, only asked when it's needed. */
    @FunctionalInterface
    public interface Key {
        String describe() throws IOException;
    }

    private final Path file;
    private final Key mods;

    public CachedList(Path file, Key mods) {
        this.file = file;
        this.mods = mods;
    }

    public List<String> read() {
        try {
            List<String> lines = AtomicFiles.readOrEmpty(file).lines().toList();
            return !lines.isEmpty() && lines.get(0).equals(key()) ? lines.subList(1, lines.size()) : List.of();
        } catch (IOException e) {
            return List.of();
        }
    }

    public void write(Collection<String> items) throws IOException {
        AtomicFiles.write(file, (key() + "\n" + String.join("\n", items)).getBytes(StandardCharsets.UTF_8));
    }

    public void delete() throws IOException {
        Files.deleteIfExists(file);
    }

    private String key() throws IOException {
        return Checksum.of(List.of(mods.describe()));
    }
}
