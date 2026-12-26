package dev.swiftboot.early;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Cached files, in a folder named after a hash of their inputs. If anything is missing or corrupt the whole set is
 * ignored.
 */
final class FileCache {
    private static final String INDEX = "index.txt";
    private static final String SEPARATOR = "\t";

    private final Path root;
    private final String key;
    private final Map<String, Path> stored;
    private final Map<String, Path> added = new ConcurrentHashMap<>();

    FileCache(Path root, String key) {
        this.root = root;
        this.key = key;
        this.stored = read(root.resolve(key));
    }

    Path find(String name) {
        return stored.get(name);
    }

    boolean contains(Path file) {
        return stored.containsValue(file) || added.containsValue(file);
    }

    void add(String name, Path file) {
        added.put(name, file);
    }

    /** Saves the added files as a new set. It only gets its final name when complete. */
    void save() throws IOException {
        if (added.isEmpty() || !stored.isEmpty()) {
            return;
        }
        Files.createDirectories(root);
        Path temporary = Files.createTempDirectory(root, "new-");
        try {
            List<String> index = new ArrayList<>();
            for (Map.Entry<String, Path> entry : added.entrySet()) {
                Path copy = temporary.resolve(entry.getValue().getFileName().toString());
                Files.copy(entry.getValue(), copy);
                index.add(String.join(SEPARATOR, Checksum.of(copy), copy.getFileName().toString(), entry.getKey()));
            }
            Files.write(temporary.resolve(INDEX), index);
            AtomicFiles.deleteTree(root.resolve(key));
            Files.move(temporary, root.resolve(key), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            deleteOthers();
        }
    }

    private void deleteOthers() throws IOException {
        try (Stream<Path> sets = Files.list(root)) {
            sets.filter(set -> !set.getFileName().toString().equals(key)).forEach(AtomicFiles::deleteTree);
        }
    }

    private static Map<String, Path> read(Path directory) {
        Map<String, Path> files = new HashMap<>();
        try {
            for (String line : Files.readAllLines(directory.resolve(INDEX))) {
                String[] parts = line.split(SEPARATOR, 3);
                Path file = directory.resolve(parts[1]);
                if (!Checksum.of(file).equals(parts[0])) {
                    return Map.of();
                }
                files.put(parts[2], file);
            }
            return files;
        } catch (IOException | RuntimeException e) {
            return Map.of();
        }
    }
}
