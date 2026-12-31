package dev.swiftboot.agent;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * The original stdout. The game redirects System.out to its log, and log4j drops messages logged while it's in the
 * middle of another one, which happens when a class is patched during logging.
 */
final class Console {
    private static final PrintStream OUTPUT = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);

    private Console() {
    }

    static void print(String message) {
        OUTPUT.println("[Swiftboot] " + message);
        Log.write(message);
    }

    static void problem(String message, Throwable error) {
        OUTPUT.println("[Swiftboot] " + message + ": " + error);
        Log.write(message, error);
    }
}
