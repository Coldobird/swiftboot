package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** The index has to find the same as Java. */
public final class IndexedClassPathTest {
    private static final String LISTED = "JarIndex-Version: 1.0\n\nlist.jar\na\ng\n\nmore/six.jar\na\nf\ng\n\n";

    private final List<Path> jars;
    private final TreeSet<String> names = new TreeSet<>(List.of("missing", "missing/", "a/missing.txt", "META-INF/versions/9/a/new.txt", "", "f/six.txt", "g/six.txt", "h/loose.txt"));

    private IndexedClassPathTest(List<Path> jars) throws IOException {
        this.jars = jars;
        for (Path jar : jars.stream().filter(Files::isRegularFile).toList()) {
            try (JarFile file = new JarFile(jar.toFile())) {
                file.stream().map(ZipEntry::getName).forEach(name -> {
                    names.add(name);
                    names.add(name.replaceFirst("/$", ""));
                    names.add(name.replaceFirst("^META-INF/versions/\\d+/", ""));
                    names.add(name.replaceFirst("[^/]+/?$", ""));
                });
            }
        }
    }

    public static void main(String[] arguments) throws Throwable {
        Path folder = Files.createTempDirectory("swiftboot-class-path");
        try {
            new IndexedClassPathTest(createJars(folder)).run();
        } finally {
            deleteFolder(folder);
        }
        System.out.println("OK: the index finds the same files as Java");
    }

    private void run() throws Throwable {
        int split = jars.size() - 1;
        try (Mods java = new Mods(jars); Mods indexed = new Mods(jars.subList(0, split))) {
            ModClassPath.export();
            IndexedClassPath index = IndexedClassPath.install(indexed);
            indexed.addURL(jars.get(split).toUri().toURL());
            compare(java, indexed, "without an index");
            index.update(4);
            compare(java, indexed, "with an index");
        }
        try (Mods java = new Mods(jars); Mods indexed = new Mods(jars.subList(0, split))) {
            IndexedClassPath index = IndexedClassPath.install(indexed);
            index.update(4);
            indexed.addURL(jars.get(split).toUri().toURL());
            compare(java, indexed, "with a jar that isn't in the index");
            index.update(4);
            compare(java, indexed, "with an updated index");
        }
    }

    private void compare(Mods java, Mods indexed, String state) throws IOException {
        for (String name : names) {
            URL expected = java.findResource(name);
            URL found = indexed.findResource(name);
            check(String.valueOf(expected).equals(String.valueOf(found)), name + " " + state + ": " + found + " instead of " + expected);
            check(texts(java, name).equals(texts(indexed, name)), "all of " + name + " " + state);
        }
    }

    private static List<String> texts(Mods mods, String name) throws IOException {
        return Collections.list(mods.findResources(name)).stream().map(URL::toString).toList();
    }

    private static List<Path> createJars(Path folder) throws IOException {
        List<Path> jars = new ArrayList<>();
        jars.add(jar(folder.resolve("one.jar"), "Manifest-Version: 1.0\n", "a/", "a/both.txt", "a/one.txt", "root.txt"));
        jars.add(jar(folder.resolve("two.jar"), "Manifest-Version: 1.0\nMulti-Release: true\n",
            "a/both.txt", "a/new.txt", "META-INF/versions/9/a/new.txt", "META-INF/versions/9/b/only new.txt"));
        jars.add(jar(folder.resolve("three #1.jar"), "Manifest-Version: 1.0\nClass-Path: more/four.jar\n", "c/deep/inside/three.txt"));
        Files.createDirectory(folder.resolve("more"));
        jar(folder.resolve("more/four.jar"), "Manifest-Version: 1.0\n", "a/both.txt", "d/four.txt");
        Files.createDirectories(folder.resolve("folder/h"));
        Files.writeString(folder.resolve("folder/h/loose.txt"), "");
        jars.add(folder.resolve("folder"));
        jars.add(jar(folder.resolve("list.jar"), "Manifest-Version: 1.0\n", "META-INF/INDEX.LIST", "a/list.txt", "g/list.txt"));
        jar(folder.resolve("more/six.jar"), "Manifest-Version: 1.0\n", "a/both.txt", "f/six.txt", "g/six.txt");
        jars.add(jar(folder.resolve("five.jar"), "Manifest-Version: 1.0\n", "a/both.txt", "d/four.txt", "e/five.txt"));
        return jars;
    }

    private static Path jar(Path file, String manifest, String... names) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zip.write(manifest.getBytes());
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name));
                if (name.equals("META-INF/INDEX.LIST")) {
                    zip.write(LISTED.getBytes());
                }
            }
        }
        return file;
    }

    /** Like Fabric's. */
    private static final class Mods extends URLClassLoader {
        Mods(List<Path> jars) throws IOException {
            super(new URL[0], null);
            for (Path jar : jars) {
                addURL(jar.toUri().toURL());
            }
        }

        @Override
        public void addURL(URL url) {
            super.addURL(url);
        }
    }
}
