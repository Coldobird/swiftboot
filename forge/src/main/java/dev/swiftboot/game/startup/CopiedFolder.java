package dev.swiftboot.game.startup;

import dev.swiftboot.game.InstalledMods;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * A folder a mod copies out of its jar. After a full copy we store the size and mtime of every file plus the
 * installed mods. If nothing changed, the copy can be skipped.
 */
public final class CopiedFolder {
    private final Path folder;
    private final Path stateFile;

    public CopiedFolder(Path folder) {
        this.folder = folder.toAbsolutePath().normalize();
        this.stateFile = InstalledMods.gameFolder().resolve(".cache/swiftboot/copied-" + this.folder.getFileName() + ".txt");
    }

    /** Deletes the record if something changed, since the next copy might get interrupted. */
    public boolean isUnchanged() {
        try {
            if (!Files.exists(stateFile)) {
                return false;
            }
            if (Files.isDirectory(folder) && describe().filter(readState()::equals).isPresent()) {
                return true;
            }
            Files.delete(stateFile);
        } catch (IOException | RuntimeException e) {
            System.err.println("[Swiftboot] Copying " + folder.getFileName() + " again: " + e);
            stateFile.toFile().delete();
        }
        return false;
    }

    public void save(URI source) {
        try {
            Path original = Path.of(source);
            Map<String, String> expected = files(original, attributes -> String.valueOf(attributes.size()));
            if (!expected.equals(files(folder, attributes -> String.valueOf(attributes.size())))) {
                return;
            }
            Optional<String> description = describe();
            if (description.isPresent()) {
                Files.createDirectories(stateFile.getParent());
                Files.writeString(stateFile, description.get());
            }
        } catch (IOException | RuntimeException error) {
            System.err.println("[Swiftboot] " + folder.getFileName() + " will be copied again next launch: " + error);
        }
    }

    private String readState() {
        try {
            return Files.readString(stateFile);
        } catch (IOException e) {
            return "";
        }
    }

    private Optional<String> describe() throws IOException {
        Optional<String> mods = InstalledMods.files();
        if (mods.isEmpty()) {
            return mods;
        }
        Map<String, String> files = files(folder, attributes -> attributes.size() + "|" + attributes.lastModifiedTime().toMillis());
        return Optional.of(folder + "\n" + mods.get() + "\n" + files);
    }

    // everything below root; subfolders without details
    private static Map<String, String> files(Path root, Function<BasicFileAttributes, String> details) throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> all = Files.walk(root)) {
            for (Path file : (Iterable<Path>) all::iterator) {
                if (file.equals(root)) {
                    continue;
                }
                BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
                String name = root.relativize(file).toString().replace('\\', '/').replaceAll("/$", "");
                files.put(name, attributes.isDirectory() ? "folder" : details.apply(attributes));
            }
        }
        return files;
    }
}
