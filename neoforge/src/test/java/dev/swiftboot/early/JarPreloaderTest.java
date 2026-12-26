package dev.swiftboot.early;

import cpw.mods.jarhandling.JarContents;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** A preloaded jar may only be used once, and only if the file hasn't changed. */
public final class JarPreloaderTest {
    private final JarPreloader jars = new JarPreloader(new ModDescriptions(), JarFiles.open()::findPackages);
    private final Path jar;

    private JarPreloaderTest(Path jar) {
        this.jar = jar;
    }

    public static void main(String[] args) throws IOException {
        Path jar = Files.createTempFile("swiftboot-test-", ".jar");
        try {
            new JarPreloaderTest(jar).run();
        } finally {
            Files.delete(jar);
        }
        System.out.println("OK: changed jars are opened again");
    }

    private void run() throws IOException {
        write("first.txt");
        preload();
        expect("first.txt", "a preloaded jar");
        expect("first.txt", "a jar that is opened twice");

        preload();
        write("other-name.txt");
        expect("other-name.txt", "a jar that changed after it was opened");

        write("unused.txt");
        preload();
        jars.finish();
        expect("unused.txt", "a jar that is opened after the end");
    }

    private void preload() {
        jars.preload(List.of(List.of(jar)), Runnable::run);
    }

    private void expect(String entry, String situation) throws IOException {
        try (JarContents contents = jars.take(List.of(jar))) {
            if (contents.findFile(entry).isEmpty()) {
                throw new AssertionError("wrong content for " + situation);
            }
        }
    }

    private void write(String entry) throws IOException {
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(jar))) {
            output.putNextEntry(new ZipEntry(entry));
            output.closeEntry();
        }
    }
}
