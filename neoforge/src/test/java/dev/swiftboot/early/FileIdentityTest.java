package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;

import cpw.mods.jarhandling.JarContents;
import cpw.mods.jarhandling.JarContentsBuilder;
import cpw.mods.jarhandling.SecureJar;
import cpw.mods.niofs.union.UnionFileSystem;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class FileIdentityTest {
    private static final String NESTED = "META-INF/jarjar/nested.jar";

    private final FileIdentity identity = new FileIdentity();
    private final Path directory;

    private FileIdentityTest(Path directory) {
        this.directory = directory;
    }

    public static void main(String[] args) throws Exception {
        // not in the temp folder, FileIdentity ignores files in there
        Path directory = Files.createTempDirectory(Path.of("build").toAbsolutePath(), "identity-");
        try {
            new FileIdentityTest(directory).run();
        } finally {
            AtomicFiles.deleteTree(directory);
        }
        System.out.println("OK: identities are stable and follow changes");
    }

    private void run() throws Exception {
        Path jar = directory.resolve("mod.jar");
        write(jar, "a");
        String before = outer(jar);
        String nestedBefore = nested(jar);
        check(before != null && before.equals(outer(jar)), "same file, same identity");
        check(nestedBefore != null && nestedBefore.equals(nested(jar)), "same nested file, same identity");
        check(!before.equals(nestedBefore), "nested files differ from their container");

        write(jar, "ab");
        check(!before.equals(outer(jar)), "changed file, other identity");
        check(!nestedBefore.equals(nested(jar)), "changed container, other identity of nested files");

        Path other = directory.resolve("other.jar");
        write(other, "ab");
        check(!Objects.equals(outer(jar), outer(other)), "other file, other identity");

        Path temporary = Files.createTempFile("swiftboot-test-", ".jar");
        write(temporary, "a");
        check(outer(temporary) == null, "temporary files have no identity");
        Files.delete(temporary);

        try (JarContents filtered = new JarContentsBuilder().paths(jar).pathFilter((path, base) -> true).build()) {
            check(identity(filtered) == null, "filtered jars have no identity");
        }
    }

    private String outer(Path jar) throws IOException {
        try (JarContents opened = JarContents.of(jar)) {
            return identity(opened);
        }
    }

    // same way FML's JarInJarDependencyLocator opens it
    private String nested(Path jar) throws Exception {
        try (JarContents container = JarContents.of(jar)) {
            Path inner = SecureJar.from(container).getPath(NESTED);
            URI uri = new URI("jij:" + inner.toAbsolutePath().toUri().getRawSchemeSpecificPart()).normalize();
            try (FileSystem files = FileSystems.newFileSystem(uri, Map.of("packagePath", inner));
                    JarContents opened = JarContents.of(files.getPath("/"))) {
                return identity(opened);
            }
        }
    }

    private String identity(JarContents contents) throws IOException {
        return identity.of((UnionFileSystem) SecureJar.from(contents).getRootPath().getFileSystem());
    }

    private static void write(Path jar, String content) throws IOException {
        ByteArrayOutputStream nested = new ByteArrayOutputStream();
        zip(nested, "content.txt", content.getBytes());
        zip(Files.newOutputStream(jar), NESTED, nested.toByteArray());
    }

    private static void zip(OutputStream target, String name, byte[] content) throws IOException {
        try (ZipOutputStream output = new ZipOutputStream(target)) {
            output.putNextEntry(new ZipEntry(name));
            output.write(content);
            output.closeEntry();
        }
    }
}
