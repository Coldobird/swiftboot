package dev.swiftboot.early;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Notes from the last launch. Only used as hints for what to prepare. */
final class LastLaunch {
    private final Path file;
    private final Set<String> previous;
    private final Set<String> current = Collections.synchronizedSet(new TreeSet<>());

    LastLaunch(Path file) {
        this.file = file;
        this.previous = read(file);
    }

    boolean contains(String note) {
        return previous.contains(note);
    }

    List<String> all(String prefix) {
        return previous.stream().filter(note -> note.startsWith(prefix)).map(note -> note.substring(prefix.length())).toList();
    }

    void add(String note) {
        current.add(note);
    }

    void save() throws IOException {
        List<String> notes;
        synchronized (current) {
            notes = List.copyOf(current);
        }
        if (!previous.equals(Set.copyOf(notes))) {
            AtomicFiles.write(file, String.join("\n", notes).getBytes(StandardCharsets.UTF_8));
        }
    }

    private static Set<String> read(Path file) {
        try {
            return Set.copyOf(Files.readAllLines(file));
        } catch (IOException e) {
            return Set.of();
        }
    }
}
