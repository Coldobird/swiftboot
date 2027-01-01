package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/** Rust code for 64-bit Windows, see the "native" folder. */
final class NativeCode {
    private static final String LIBRARY = "swiftboot_native.dll";
    // file functions that speedUpFiles can replace
    private static final int ALL_FILES = 3;
    private static boolean isLoaded;
    private static boolean canCloseInBackground;

    private NativeCode() {
    }

    /**
     * Speeds up file access before any mod is loaded. A DLL can only be loaded by one class loader, and the mod loader
     * loads this class again later, so this uses a copy of it. {@link #install} then hooks in front of the copy.
     */
    static void beginEarly(Path cache) {
        if (!isSupported()) {
            return;
        }
        try {
            System.load(unpack(cache.resolve("early")).toString());
            isLoaded = true;
            speedUpFiles();
            Log.write("Windows DLL loaded");
        } catch (IOException | LinkageError e) {
            Log.problem("Native code unavailable at the start of Java", e);
        }
    }

    /** Must run before many threads load classes. Returns false if the DLL can't be used, everything still works then. */
    static boolean install(Path cache) {
        if (!isSupported()) {
            return false;
        }
        try {
            System.load(unpack(cache).toString());
            isLoaded = true;
            int refusal = speedUpVmLock();
            if (refusal != 0) {
                Log.print("Could not speed up Java's internal lock, reason " + refusal);
            }
            canCloseInBackground = speedUpFiles() == ALL_FILES;
            Log.write("Windows DLL loaded");
            return true;
        } catch (IOException | LinkageError e) {
            Log.problem("Native code unavailable", e);
            return false;
        }
    }

    /** Until the menu shows. Adds to the hooks for that. */
    static void closeInBackground() {
        if (canCloseInBackground) {
            startBackgroundClosing();
            LaunchHooks.when(Hooks.MENU_SHOWN, NativeCode::stopBackgroundClosing);
            LaunchHooks.when(Hooks.FAILED, NativeCode::stopBackgroundClosing);
        }
    }

    /** Name and driver version of each, empty without the DLL. */
    static List<String> graphicsCards() {
        return isLoaded ? graphicsDrivers().lines().toList() : List.of();
    }

    /** Name and version of every DLL in this process, empty without ours. */
    static List<String> libraries() {
        return isLoaded ? loadedLibraries().lines().toList() : List.of();
    }

    // Java calls 64-bit Intel and AMD processors amd64
    static boolean isSupported() {
        return System.getProperty("os.name", "").startsWith("Windows") && System.getProperty("os.arch", "").equals("amd64");
    }

    // Java can only load a DLL from a real file, not from inside a jar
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

    /** Returns the zip's number for {@link #readEntry}, or -1. */
    static native int openZip(String path);

    /** Returns null if Java has to read the entry. */
    static native byte[] readEntry(int file, long header, long packedSize, int size, int method, int checksum);

    /** Closes all zips. No more can be opened after this. */
    static native void closeZips();

    /** Returns how many file functions were replaced. */
    private static native int speedUpFiles();

    /** Closes config files on other threads, because closing waits for the virus scanner. Returns how many functions were replaced. */
    private static native int startBackgroundClosing();

    private static native void stopBackgroundClosing();

    private static native String graphicsDrivers();

    private static native String loadedLibraries();

    /** Returns 0, or the reason nothing was changed ({@code Refusal} in vm_lock.rs). */
    private static native int speedUpVmLock();
}
