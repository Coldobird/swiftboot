package dev.swiftboot.game.startup;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/** Skips writing files that already have the right content, because antivirus rescans every file that gets written. */
public final class WriteIfChanged {
    private WriteIfChanged() {
    }

    public static Path writeString(Path file, CharSequence text) throws IOException {
        return hasContent(file, text) ? file : Files.writeString(file, text);
    }

    public static long copy(InputStream content, Path file) throws IOException {
        byte[] bytes = content.readAllBytes();
        if (hasContent(file, bytes)) {
            return bytes.length;
        }
        return Files.copy(new ByteArrayInputStream(bytes), file, StandardCopyOption.REPLACE_EXISTING);
    }

    public static boolean hasContent(Path file, CharSequence text) {
        try {
            return Files.isRegularFile(file) && Files.readString(file).contentEquals(text);
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean hasContent(Path file, byte[] bytes) {
        try {
            return Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.size(file) == bytes.length && Arrays.equals(Files.readAllBytes(file), bytes);
        } catch (IOException e) {
            return false;
        }
    }
}
