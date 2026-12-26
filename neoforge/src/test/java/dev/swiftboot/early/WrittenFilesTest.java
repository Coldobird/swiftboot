package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Uses settings files in every way right after they were written, while other threads may still be closing them. */
public final class WrittenFilesTest {
    private static final int THREADS = 8;
    private static final int ROUNDS = 40;
    private static final FileTime OLD = FileTime.fromMillis(1_600_000_000_000L);

    private final Path folder;

    private WrittenFilesTest(Path folder) {
        this.folder = folder;
    }

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("written João");
        check(NativeCode.install(root.resolve("cache")) == NativeCode.isSupported(), "native code didn't load");
        NativeCode.closeInBackground();
        ExecutorService threads = Executors.newFixedThreadPool(THREADS);
        try {
            List<Future<Void>> results = threads.invokeAll(IntStream.range(0, THREADS)
                .mapToObj(i -> (Callable<Void>) () -> new WrittenFilesTest(Files.createDirectory(root.resolve("folder " + i))).run()).toList());
            for (Future<Void> result : results) {
                result.get();
            }
        } finally {
            threads.shutdown();
        }
        System.out.println("OK: files can be used at once after " + THREADS * ROUNDS + " rounds of writing");
    }

    private Void run() throws IOException {
        for (int round = 0; round < ROUNDS; round++) {
            String text = "{\"round\": " + round + "}" + " ".repeat(round * 100);
            readAndReplace(text);
            keepTime(text);
            moveAndDelete(text);
            useOldFiles(text);
        }
        Files.delete(folder);
        return null;
    }

    private void readAndReplace(String text) throws IOException {
        Path file = folder.resolve("Read.json");
        Files.writeString(file, "old");
        expect("old", Files.readString(file));
        Files.writeString(file, text);
        expect(text, Files.readString(file));
        try (Stream<Path> listed = Files.find(folder, 1, (path, attributes) -> attributes.isRegularFile() && attributes.size() == text.length())) {
            expect(List.of(file), listed.toList());
        }
        Files.delete(file);
        expect(false, Files.exists(file));
    }

    private void keepTime(String text) throws IOException {
        Path file = folder.resolve("time.toml");
        Files.writeString(file, text);
        Files.setLastModifiedTime(file, OLD);
        expect(OLD, Files.getLastModifiedTime(file));
        Files.writeString(file, text);
        FileTime written = Files.getLastModifiedTime(file);
        Files.readString(file);
        expect(written, Files.getLastModifiedTime(file));
        Files.delete(file);
    }

    private void moveAndDelete(String text) throws IOException {
        Path draft = folder.resolve("draft.json");
        Path done = folder.resolve("done.json");
        for (int i = 0; i < 2; i++) {
            Files.writeString(draft, text + i);
            Files.move(draft, done, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            expect(text + i, Files.readString(done));
        }
        Path copy = Files.copy(done, folder.resolve("copy.txt"));
        expect(text + 1, Files.readString(copy));
        Path inner = Files.createDirectory(folder.resolve("inner"));
        Files.writeString(inner.resolve("deep.cfg"), text);
        Path moved = Files.move(inner, folder.resolve("moved"));
        expect(text, Files.readString(moved.resolve("deep.cfg")));
        Files.delete(moved.resolve("deep.cfg"));
        Files.delete(moved);
        Files.delete(copy);
        Files.delete(done);
    }

    /** The same through {@link File}, which asks Windows with other calls. */
    private void useOldFiles(String text) throws IOException {
        File file = folder.resolve("old.properties").toFile();
        File renamed = folder.resolve("renamed.properties").toFile();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        expect((long) text.length(), file.length());
        expect(true, file.setLastModified(OLD.toMillis()));
        expect(OLD.toMillis(), file.lastModified());
        try (FileOutputStream out = new FileOutputStream(file, true)) {
            out.write('!');
        }
        expect(true, file.renameTo(renamed));
        expect(text + "!", Files.readString(renamed.toPath()));
        expect(true, renamed.delete());
        expect(0, folder.toFile().list().length);
    }

    private static void expect(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + ", not " + actual);
        }
    }
}
