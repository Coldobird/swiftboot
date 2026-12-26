package dev.swiftboot.game.startup;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class UnpackedFiles {
    private final File jar;
    private final String prefix;
    private final Path folder;

    /** @param prefix prefix of the entries to extract, the rest of the name is the path inside the folder */
    public UnpackedFiles(File jar, String prefix, File folder) {
        this.jar = jar;
        this.prefix = prefix.startsWith("/") ? prefix.substring(1) : prefix;
        this.folder = folder.toPath();
    }

    /** True if every file exists with the same content as in the jar, so extracting can be skipped. */
    public boolean areComplete() {
        if (!jar.isFile()) {
            return false;
        }
        boolean found = false;
        try (ZipFile zip = new ZipFile(jar)) {
            for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements(); ) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory() || !entry.getName().startsWith(prefix)) {
                    continue;
                }
                if (!isUnpacked(entry)) {
                    return false;
                }
                found = true;
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return found;
    }

    private boolean isUnpacked(ZipEntry entry) throws IOException {
        String name = entry.getName().substring(prefix.length()).replaceFirst("^[/\\\\]+", "");
        Path file = folder.resolve(name);
        if (name.isEmpty() || name.contains("..") || !Files.isRegularFile(file) || Files.size(file) != entry.getSize()) {
            return false;
        }
        CRC32 checksum = new CRC32();
        checksum.update(Files.readAllBytes(file));
        return checksum.getValue() == entry.getCrc();
    }
}
