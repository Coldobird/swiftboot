package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.modJars;

import cpw.mods.jarhandling.JarContents;
import cpw.mods.jarhandling.SecureJar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class JarFilesTest {
    private final JarFiles files = JarFiles.open();
    private int jars;
    private int folders;
    private int found;

    private JarFilesTest() {
    }

    public static void main(String[] args) throws IOException {
        JarFilesTest test = new JarFilesTest();
        Path jar = Files.createTempFile("swiftboot-test-", ".jar");
        try {
            test.oddNames(jar);
        } finally {
            Files.delete(jar);
        }
        for (Path mod : modJars()) {
            test.compare(mod);
        }
        System.out.println("OK: " + test.found + " files in " + test.folders + " folders and the packages of " + test.jars + " jars are the same");
    }

    private void oddNames(Path jar) throws IOException {
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (String name : List.of(
                "assets/a/", "assets/a/b/c.txt", "assets/a/b.txt", "assets/a/b/c/d.txt", "assets/a/b-c/e.txt", "assets/ab/f.txt", "assets/a/ä/ö.txt",
                "top.txt", "Top.class", "code/First.class", "code/inner/Second.class", "code/inner/text.txt",
                "META-INF/versions/21/code/Third.class", "META-INFO/Fourth.class")) {
                output.putNextEntry(new ZipEntry(name));
                output.closeEntry();
            }
        }
        compare(jar);
        try (JarContents contents = JarContents.of(jar)) {
            Path root = SecureJar.from(contents).getRootPath();
            expect(List.of(), files.apply(root.resolve("assets").resolve("a"), "missing"), "a missing folder");
            if (files.apply(root.resolve("assets").resolve("a"), "b.txt") != null) {
                throw new AssertionError("a file was listed as a folder");
            }
        }
    }

    private void compare(Path jar) throws IOException {
        try (JarContents indexed = JarContents.of(jar); JarContents walked = JarContents.of(jar)) {
            files.findPackages(indexed);
            expect(walked.getPackages(), indexed.getPackages(), "packages of " + jar);
            Path root = SecureJar.from(walked).getRootPath();
            for (String type : List.of("assets", "data", "nothing")) {
                for (Path namespace : children(root.resolve(type))) {
                    compare(namespace, "");
                    for (Path inside : children(namespace)) {
                        compare(namespace, inside.getFileName().toString());
                    }
                }
            }
        }
        jars++;
    }

    private static List<Path> children(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> children = Files.list(folder)) {
            return children.filter(Files::isDirectory).toList();
        }
    }

    private void compare(Path root, String inside) throws IOException {
        Path start = inside.isEmpty() ? root : root.resolve(inside);
        Set<String> expected;
        try (Stream<Path> walk = Files.find(start, Integer.MAX_VALUE, (file, attributes) -> attributes.isRegularFile())) {
            expected = walk.map(file -> root.relativize(file).toString()).collect(Collectors.toCollection(TreeSet::new));
        }
        List<String> actual = files.apply(root, inside);
        expect(expected, actual == null ? null : new TreeSet<>(actual), "files in " + start);
        folders++;
        found += expected.size();
    }

    private static void expect(Object expected, Object actual, String what) {
        if (!expected.equals(actual)) {
            throw new AssertionError("different " + what + ": expected " + expected + " but got " + actual);
        }
    }
}
