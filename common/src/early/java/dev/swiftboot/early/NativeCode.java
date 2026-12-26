package dev.swiftboot.early;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** The part of this mod written in Rust, for 64-bit Windows; its source is in the folder "native". */
final class NativeCode {
    private static final String LIBRARY = "swiftboot_native.dll";
    /** All of Java's calls about files that can be faster. */
    private static final int ALL_FILES = 3;
    private static boolean canCloseLater;

    private NativeCode() {
    }

    /**
     * Speeds up Java's calls about files, before any mod is loaded. Java lets only one class loader have a library, and the
     * mod loader will load this class once more, so this uses a copy. {@link #install} then puts its own calls in front.
     */
    static void beginEarly(Path cache) {
        if (!isSupported()) {
            return;
        }
        try {
            System.load(unpack(cache.resolve("early")).toString());
            speedUpFiles();
        } catch (IOException | LinkageError unavailable) {
            System.err.println("[Swiftboot] Native code unavailable at the start of Java: " + unavailable);
        }
    }

    /** Has to run before many threads load classes. Without it, everything works at Java's own speed. */
    static boolean install(Path cache) {
        if (!isSupported()) {
            return false;
        }
        try {
            System.load(unpack(cache).toString());
            int refusal = speedUpVmLock();
            if (refusal != 0) {
                System.err.println("[Swiftboot] Java keeps its own lock: " + refusal);
            }
            canCloseLater = speedUpFiles() == ALL_FILES;
            return true;
        } catch (IOException | LinkageError unavailable) {
            System.err.println("[Swiftboot] Native code unavailable: " + unavailable);
            return false;
        }
    }

    static void closeLater() {
        if (canCloseLater) {
            closeElsewhere();
        }
    }

    // Java calls 64-bit Intel and AMD processors amd64
    static boolean isSupported() {
        return System.getProperty("os.name", "").startsWith("Windows") && System.getProperty("os.arch", "").equals("amd64");
    }

    /** Java can only load a library from a file of its own. */
    private static Path unpack(Path cache) throws IOException {
        byte[] content;
        try (InputStream library = NativeCode.class.getResourceAsStream("/" + LIBRARY)) {
            if (library == null) {
                throw new IOException(LIBRARY + " is missing in the jar");
            }
            content = library.readAllBytes();
        }
        Path file = cache.resolve("native").resolve(Checksum.of(content, content.length)).resolve(LIBRARY);
        if (!Files.isRegularFile(file) || !Arrays.equals(Files.readAllBytes(file), content)) {
            AtomicFiles.write(file, content);
        }
        return file;
    }

    /** Returns a number for {@link #readEntry}, or -1. */
    static native int openZip(String path);

    /** Returns null if Java has to read the entry. */
    static native byte[] readEntry(int file, long header, long packedSize, int size, int method, int checksum);

    /** Closes every zip for good. */
    static native void closeZips();

    /** Returns how many of Java's calls about files were replaced. */
    private static native int speedUpFiles();

    /** Lets other threads close settings files, which waits for virus scanners. Returns how many calls were replaced. */
    private static native int closeElsewhere();

    /** Ends what {@link #closeElsewhere} began. */
    static native void closeAtOnce();

    /** Returns 0, or a number that says why nothing was changed. */
    private static native int speedUpVmLock();
}
