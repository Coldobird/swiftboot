package dev.swiftboot.early;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class InstalledMods {
    private final Path game;
    private String description;

    InstalledMods(Path game) {
        this.game = game;
    }

    synchronized String describe() throws IOException {
        if (description == null) {
            description = createDescription();
        }
        return description;
    }

    /** Only the jars, without anything the game could change by starting. */
    String describeJars() throws IOException {
        Path mods = game.resolve("mods");
        List<String> parts = new ArrayList<>();
        for (Path file : files(mods)) {
            String name = mods.relativize(file).toString();
            // Sinytra Connector writes jars to a hidden folder
            if (name.endsWith(".jar") && !name.startsWith(".")) {
                parts.add(name + " " + Files.size(file));
            }
        }
        return String.join("\n", parts);
    }

    private String createDescription() throws IOException {
        List<String> parts = new ArrayList<>();
        parts.add(System.getProperty("java.vm.version") + " " + System.getProperty("java.home"));
        parts.add(System.getProperty("java.class.path") + " " + System.getProperty("jdk.module.path"));
        for (Path file : files(game.resolve("mods"))) {
            FileState state = FileState.of(file);
            parts.add(file + " " + state.size() + " " + state.modified().toMillis());
        }
        for (Path file : files(game.resolve("config"))) {
            if (file.getFileName().toString().toLowerCase(Locale.ROOT).contains("mixin")) {
                parts.add(file + " " + Arrays.hashCode(settings(file)));
            }
        }
        return String.join("\n", parts);
    }

    // some mods rewrite their config every launch with a timestamp comment
    private static byte[] settings(Path file) throws IOException {
        // Latin-1 can decode any file
        String text = Files.readString(file, StandardCharsets.ISO_8859_1);
        return text.lines().filter(line -> !line.startsWith("#")).collect(Collectors.joining("\n")).getBytes(StandardCharsets.ISO_8859_1);
    }

    private static List<Path> files(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        List<Path> files = new ArrayList<>();
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            // The mods folder or files in it can be links shared by several instances. FOLLOW_LINKS only detects
            // cycles by opening every folder several times.
            @Override
            public FileVisitResult preVisitDirectory(Path inner, BasicFileAttributes attributes) throws IOException {
                if (attributes.isOther()) {
                    files.addAll(behindLink(inner));
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                if (attributes.isRegularFile()) {
                    files.add(file);
                } else {
                    files.addAll(behindLink(file));
                }
                return FileVisitResult.CONTINUE;
            }
        });
        files.sort(null);
        return files;
    }

    private static List<Path> behindLink(Path link) throws IOException {
        try (Stream<Path> files = Files.walk(link, FileVisitOption.FOLLOW_LINKS)) {
            return files.filter(Files::isRegularFile).toList();
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }
}
