package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.stream.Stream;

public final class FileCacheTest {
    private final Path directory;
    private final Path root;

    private FileCacheTest(Path directory) {
        this.directory = directory;
        this.root = directory.resolve("cache");
    }

    public static void main(String[] args) throws IOException {
        Path directory = Files.createTempDirectory("swiftboot-test-");
        try {
            new FileCacheTest(directory).run();
        } finally {
            AtomicFiles.deleteTree(directory);
        }
        System.out.println("OK: cached files are only reused when key and content match");
    }

    private void run() throws IOException {
        store("key1", "first");
        expect("first", "key1");
        expect(null, "key2");

        store("key2", "second");
        expect("second", "key2");
        expect(null, "key1");
        try (Stream<Path> sets = Files.list(root)) {
            check(sets.count() == 1, "old sets are deleted");
        }

        Path stored = new FileCache(root, "key2").find("a file");
        Files.writeString(stored, "secomd");
        expect(null, "key2");
        store("key2", "third");
        expect("third", "key2");

        Files.delete(new FileCache(root, "key2").find("a file"));
        expect(null, "key2");
        store("key2", "fourth");
        Files.writeString(root.resolve("key2/index.txt"), "garbage");
        expect(null, "key2");
    }

    private void store(String key, String content) throws IOException {
        Path file = Files.writeString(directory.resolve("source.txt"), content);
        FileCache files = new FileCache(root, key);
        files.add("a file", file);
        files.save();
    }

    private void expect(String content, String key) throws IOException {
        Path file = new FileCache(root, key).find("a file");
        String actual = file == null ? null : Files.readString(file);
        check(Objects.equals(content, actual), key + ": expected " + content + " but got " + actual);
    }
}
