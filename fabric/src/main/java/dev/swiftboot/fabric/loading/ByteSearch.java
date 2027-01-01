package dev.swiftboot.fabric.loading;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Searches a class file for any of a few short strings. */
final class ByteSearch {
    private final String[] texts;

    ByteSearch(List<byte[]> texts) {
        this.texts = texts.stream().map(ByteSearch::oneCharPerByte).toArray(String[]::new);
    }

    boolean isIn(byte[] data) {
        String chars = oneCharPerByte(data);
        for (String text : texts) {
            if (chars.indexOf(text) >= 0) {
                return true;
            }
        }
        return false;
    }

    /** Where it starts, or -1. */
    static int indexOf(byte[] data, byte[] text) {
        return oneCharPerByte(data).indexOf(oneCharPerByte(text));
    }

    // ISO 8859-1 maps each byte to one char, so this gets us the String.indexOf intrinsic
    private static String oneCharPerByte(byte[] bytes) {
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }
}
