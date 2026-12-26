package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.DosFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** Puts the native code in place while many threads load classes, and compares what Java says about files before and after. */
public final class NativeCodeTest {
    /** Threads that load classes until they are told to stop. */
    private static final class ClassStorm {
        private static final int THREADS = 2 * Runtime.getRuntime().availableProcessors();
        private final AtomicBoolean stop = new AtomicBoolean();
        private final AtomicInteger loaded = new AtomicInteger();
        private final List<Throwable> failures = new ArrayList<>();
        private final List<Thread> threads = new ArrayList<>();

        void start() {
            for (int i = 0; i < THREADS; i++) {
                Thread thread = new Thread(this::load, "storm-" + i);
                thread.setDaemon(true);
                threads.add(thread);
                thread.start();
            }
        }

        private void load() {
            try {
                for (int i = 0; !stop.get(); i++) {
                    String name = Thread.currentThread().getName().replace('-', '_') + "_" + i;
                    if (!new OneClass().define(name).getName().equals(name)) {
                        throw new AssertionError("wrong class for " + name);
                    }
                    loaded.incrementAndGet();
                }
            } catch (Throwable failure) {
                synchronized (failures) {
                    failures.add(failure);
                }
            }
        }

        void awaitMore(int count) throws InterruptedException {
            int target = loaded.get() + count;
            long end = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            while (loaded.get() < target) {
                if (System.nanoTime() > end) {
                    throw new AssertionError("threads stand still after " + loaded + " classes");
                }
                Thread.sleep(5);
            }
        }

        void end() throws InterruptedException {
            stop.set(true);
            for (Thread thread : threads) {
                thread.join(10_000);
                if (thread.isAlive()) {
                    throw new AssertionError(thread.getName() + " never came back");
                }
            }
            if (!failures.isEmpty()) {
                throw new AssertionError(failures.toString(), failures.get(0));
            }
        }
    }

    private static final class OneClass extends ClassLoader {
        Class<?> define(String name) {
            ClassWriter writer = new ClassWriter(0);
            writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
            for (int i = 0; i < 20; i++) {
                writer.visitField(Opcodes.ACC_PUBLIC, "field" + i, "I", null, null);
            }
            byte[] code = writer.toByteArray();
            return defineClass(name, code, 0, code.length);
        }
    }

    private final List<Path> files = new ArrayList<>();

    private NativeCodeTest(Path mods) throws IOException {
        try (Stream<Path> found = Files.list(mods)) {
            found.limit(300).forEach(files::add);
        }
        files.add(mods);
        files.add(mods.resolve("missing.jar"));
        files.add(mods.resolve("missing/missing.jar"));
        Path root = mods.toAbsolutePath().getRoot();
        files.add(root);
        // On Windows: a file in use, a link to a folder, one that is off limits, a device, and a drive that does not exist.
        for (String special : List.of("pagefile.sys", "Documents and Settings", "Windows/System32/config/SAM", "nul")) {
            files.add(root.resolve(special));
        }
        if (File.separatorChar == '\\') {
            files.add(Path.of("Q:\\missing"));
        }
    }

    public static void main(String[] args) throws Exception {
        Path cache = Files.createTempDirectory("native João");
        new NativeCodeTest(Path.of(System.getProperty("swiftboot.mods"))).run(cache);
        // The library stays in use until this program ends.
        cache.toFile().deleteOnExit();
    }

    private void run(Path cache) throws Exception {
        List<String> before = answers();
        ClassStorm storm = new ClassStorm();
        storm.start();
        storm.awaitMore(500);
        check(NativeCode.install(cache) == NativeCode.isSupported(), "native code didn't load");
        NativeCode.closeInBackground();
        storm.awaitMore(20_000);
        storm.end();
        List<String> after = answers();
        for (int i = 0; i < before.size(); i++) {
            if (!before.get(i).equals(after.get(i))) {
                throw new AssertionError("Java said " + before.get(i) + ", now " + after.get(i));
            }
        }
        check(NativeCode.install(cache) == NativeCode.isSupported(), "native code didn't load");
        NativeCode.closeInBackground();
        System.out.println("OK: classes load and " + before.size() + " answers about files are the same with native code");
    }

    private List<String> answers() {
        List<String> answers = new ArrayList<>();
        for (Path file : files) {
            File old = file.toFile();
            answers.add(file + ": " + attributes(file) + Files.exists(file) + Files.isDirectory(file) + Files.isWritable(file) + store(file)
                + old.exists() + old.length() + old.lastModified() + old.isDirectory());
        }
        return answers;
    }

    private static String attributes(Path file) {
        try {
            DosFileAttributes found = Files.readAttributes(file, DosFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            return String.join(" ", found.creationTime().toString(), found.lastModifiedTime().toString(), "" + found.size(), "" + found.isDirectory(),
                "" + found.isSymbolicLink(), "" + found.isOther(), "" + found.isHidden(), "" + found.isReadOnly(), "" + found.isSystem());
        } catch (IOException | UnsupportedOperationException error) {
            return error.toString();
        }
    }

    private static String store(Path file) {
        try {
            return Files.getFileStore(file).toString();
        } catch (IOException error) {
            return error.toString();
        }
    }
}
