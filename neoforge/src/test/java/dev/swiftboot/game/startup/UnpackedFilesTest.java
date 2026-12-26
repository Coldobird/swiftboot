package dev.swiftboot.game.startup;

import static dev.swiftboot.TestUtil.deleteFolder;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class UnpackedFilesTest {
    private final Path jar;
    private final Path folder;

    private UnpackedFilesTest(Path temporary) throws IOException {
        jar = temporary.resolve("mod.jar");
        folder = temporary.resolve("themes");
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            add(zip, "assets/theme/a/one.png", "first");
            add(zip, "assets/theme/a/sub/two.png", "second");
            add(zip, "assets/other.png", "other");
        }
        Files.createDirectories(folder.resolve("sub"));
        restore();
    }

    private static void add(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes());
    }

    private void restore() throws IOException {
        Files.writeString(folder.resolve("one.png"), "first");
        Files.writeString(folder.resolve("sub/two.png"), "second");
    }

    private void expect(boolean complete, String prefix, String situation) {
        if (new UnpackedFiles(jar.toFile(), prefix, folder.toFile()).areComplete() != complete) {
            throw new AssertionError(situation + ": expected complete=" + complete);
        }
    }

    private void run() throws IOException {
        expect(true, "assets/theme/a", "all files unpacked");
        expect(true, "/assets/theme/a", "leading slash");
        Files.writeString(folder.resolve("own.png"), "from the player");
        expect(true, "assets/theme/a", "an additional file");
        expect(false, "assets/missing", "nothing to unpack");
        Files.writeString(folder.resolve("one.png"), "fIrst");
        expect(false, "assets/theme/a", "same size, other content");
        restore();
        Files.writeString(folder.resolve("one.png"), "longer than before");
        expect(false, "assets/theme/a", "other size");
        restore();
        Files.delete(folder.resolve("sub/two.png"));
        expect(false, "assets/theme/a", "a deleted file");
        restore();
        Files.writeString(jar, "no zip");
        expect(false, "assets/theme/a", "a damaged jar");
        Files.delete(jar);
        expect(false, "assets/theme/a", "no jar");
    }

    public static void main(String[] arguments) throws IOException {
        Path temporary = Files.createTempDirectory("swiftboot-unpacked");
        try {
            new UnpackedFilesTest(temporary).run();
        } finally {
            deleteFolder(temporary);
        }
        System.out.println("UnpackedFilesTest: complete, changed, deleted and damaged files");
    }
}
