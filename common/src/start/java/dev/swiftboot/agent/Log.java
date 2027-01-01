package dev.swiftboot.agent;

import java.util.function.BiConsumer;

/** Prints messages and passes them on to the log file. Messages must not contain paths or anything the player entered. */
public final class Log {
    private Log() {
    }

    public static void print(String message) {
        System.err.println("[Swiftboot] " + message);
        write(message);
    }

    public static void problem(String message, Throwable error) {
        System.err.println("[Swiftboot] " + message + ": " + error);
        write(message, error);
    }

    /** Only to the log file. */
    public static void write(String message) {
        write(message, null);
    }

    // the file belongs to a class loader that can't always be seen from here
    @SuppressWarnings("unchecked")
    static void write(String message, Throwable error) {
        if (System.getProperties().get(Hooks.LOG) instanceof BiConsumer<?, ?> file) {
            ((BiConsumer<String, Throwable>) file).accept(message, error);
        }
    }
}
