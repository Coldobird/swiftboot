package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.modJars;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class OpenZipsTest {
    private static final String NESTED = "META-INF/jars/";

    private final OpenZips zips = new OpenZips();

    public static void main(String[] args) throws IOException {
        new OpenZipsTest().run();
    }

    private void run() throws IOException {
        List<Path> jars = modJars();
        for (Path jar : jars) {
            zips.open(jar);
        }
        for (Path jar : jars) {
            Map<String, String> entries = entries(jar);
            Set<String> nested = new TreeSet<>(entries.keySet());
            nested.removeIf(name -> !name.startsWith(NESTED) || name.endsWith("/"));
            Set<String> found = names(zips.nestedNames(jar));
            found.removeIf(name -> !name.contains(".jar"));
            check(found.equals(nested), jar + ": expected " + nested + " but got " + found);
            boolean versions = entries.keySet().stream().anyMatch(name -> name.startsWith("META-INF/versions/"));
            for (String entry : List.of("fabric.mod.json", "META-INF/MANIFEST.MF")) {
                for (String text : List.of("jars", "voxy", "Manifest-Version")) {
                    String content = entries.getOrDefault(entry, "");
                    boolean expected = content.contains(text) || content.contains("\\u") || versions;
                    check(passes(jar, entry, text) == expected, jar + ": wrong answer for " + text + " in " + entry);
                }
            }
        }
        zips.finish();
        System.out.println("OK: entries of " + jars.size() + " mods match");
    }

    private boolean passes(Path jar, String entry, String text) {
        try {
            zips.requireText(jar, entry, text);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static Map<String, String> entries(Path jar) throws IOException {
        Map<String, String> entries = new HashMap<>();
        try (ZipInputStream stream = new ZipInputStream(Files.newInputStream(jar))) {
            for (ZipEntry entry = stream.getNextEntry(); entry != null; entry = stream.getNextEntry()) {
                boolean small = entry.getName().endsWith(".json") || entry.getName().endsWith(".MF");
                entries.put(entry.getName(), small ? new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1) : "");
            }
        }
        return entries;
    }

    private static Set<String> names(ZipInputStream stream) throws IOException {
        Set<String> names = new TreeSet<>();
        try (stream) {
            for (ZipEntry entry = stream.getNextEntry(); entry != null; entry = stream.getNextEntry()) {
                names.add(entry.getName());
            }
        }
        return names;
    }
}
