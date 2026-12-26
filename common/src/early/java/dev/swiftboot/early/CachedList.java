package dev.swiftboot.early;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;

/** One item per line, only valid for the same set of mods. */
final class CachedList {
    private final Path file;
    private final InstalledMods mods;

    CachedList(Path file, InstalledMods mods) {
        this.file = file;
        this.mods = mods;
    }

    List<String> read() {
        try {
            List<String> lines = AtomicFiles.readOrEmpty(file).lines().toList();
            return !lines.isEmpty() && lines.get(0).equals(key()) ? lines.subList(1, lines.size()) : List.of();
        } catch (IOException e) {
            return List.of();
        }
    }

    void write(Collection<String> items) throws IOException {
        AtomicFiles.write(file, (key() + "\n" + String.join("\n", items)).getBytes(StandardCharsets.UTF_8));
    }

    private String key() throws IOException {
        return Checksum.of(List.of(mods.describe()));
    }
}
