package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Compares every file inside real mods, read by many threads, with what Java reads; also from damaged and replaced zips. */
public final class MappedZipsTest {
    private final Path folder;
    private final MappedZips zips = new MappedZips();
    private final AtomicInteger fromNativeCode = new AtomicInteger();

    private MappedZipsTest(Path folder) throws ReflectiveOperationException {
        this.folder = folder;
    }

    public static void main(String[] args) throws Exception {
        Path folder = Files.createTempDirectory("zips João");
        if (!NativeCode.isSupported()) {
            System.out.println("No native code for this computer");
            return;
        }
        check(NativeCode.install(folder), "native code didn't load");
        new MappedZipsTest(folder).run(Path.of(System.getProperty("swiftboot.mods")));
    }

    private void run(Path mods) throws Exception {
        List<Path> jars;
        try (Stream<Path> files = Files.list(mods)) {
            jars = files.filter(file -> file.toString().endsWith(".jar")).limit(60).toList();
        }
        AtomicInteger compared = new AtomicInteger();
        for (Path jar : jars) {
            try (FileSystem zip = FileSystems.newFileSystem(jar); ZipFile expected = new ZipFile(jar.toFile())) {
                expected.stream().filter(entry -> !entry.isDirectory()).toList().parallelStream().forEach(entry -> {
                    byte[] found = read(zip, entry.getName());
                    if (found != null && !Arrays.equals(found, read(expected, entry))) {
                        throw new AssertionError(entry + " of " + jar + " differs");
                    }
                    compared.incrementAndGet();
                });
            }
        }
        if (fromNativeCode.get() < compared.get() * 0.5) {
            throw new AssertionError("only " + fromNativeCode + " of " + compared + " files were read by native code");
        }
        damaged();
        rewritten();
        zips.finish();
        try (FileSystem zip = FileSystems.newFileSystem(jars.get(0)); ZipFile names = new ZipFile(jars.get(0).toFile())) {
            String name = names.stream().filter(entry -> !entry.isDirectory()).findFirst().orElseThrow().getName();
            if (IntStream.range(0, 10).anyMatch(i -> read(zip, name) != null)) {
                throw new AssertionError("still reading after the end");
            }
        }
        System.out.println("OK: " + fromNativeCode + " files from " + jars.size() + " mods are the same with native code");
    }

    /** Mods write their own zips again while the game starts. */
    private void rewritten() throws IOException {
        Path file = folder.resolve("written.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new ZipEntry("text"));
            out.write(1);
        }
        try (FileSystem zip = FileSystems.newFileSystem(file)) {
            for (int i = 0; i < 4; i++) {
                read(zip, "text");
            }
        }
        Files.write(file, new byte[1]);
    }

    /** Each of the damaged bytes has to be noticed. */
    private void damaged() throws IOException {
        Path file = folder.resolve("damaged.jar");
        byte[] text = "Swiftboot reads this text from a zip. ".repeat(200).getBytes();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new ZipEntry("text"));
            out.write(text);
        }
        byte[] content = Files.readAllBytes(file);
        for (int at = 0; at < content.length - 80; at += 3) {
            byte[] changed = content.clone();
            changed[at] ^= 0x55;
            Path copy = folder.resolve("damaged-" + at + ".jar");
            Files.write(copy, changed);
            try (FileSystem zip = FileSystems.newFileSystem(copy)) {
                for (int i = 0; i < 4; i++) {
                    byte[] found = read(zip, "text");
                    if (found != null && !Arrays.equals(found, text)) {
                        throw new AssertionError("wrong content after a change at " + at);
                    }
                }
            } catch (IOException unreadable) {
                // Java already refuses the list of contents.
            }
        }
    }

    /** What stands in for Java's own reading; null when it would do it itself. */
    private byte[] read(FileSystem zip, String name) {
        try {
            var find = TrustedLookup.get().unreflect(zip.getClass().getDeclaredMethod("getEntry", byte[].class));
            Object entry = find.invoke(zip, ("/" + name).getBytes("UTF-8"));
            InputStream found = entry == null ? null : zips.read(zip, entry);
            if (found == null) {
                return null;
            }
            fromNativeCode.incrementAndGet();
            return found.readAllBytes();
        } catch (Throwable error) {
            throw new AssertionError(name, error);
        }
    }

    private static byte[] read(ZipFile zip, ZipEntry entry) {
        try (InputStream content = zip.getInputStream(entry)) {
            return content.readAllBytes();
        } catch (IOException error) {
            throw new AssertionError(entry.getName(), error);
        }
    }
}
