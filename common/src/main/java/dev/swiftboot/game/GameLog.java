package dev.swiftboot.game;

import com.mojang.blaze3d.platform.GlUtil;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Passes messages to Swiftboot's log file, which the early code writes. */
public final class GameLog {
    private static final Logger LOGGER = LoggerFactory.getLogger("swiftboot");

    private GameLog() {
    }

    /** The message must not contain paths or anything the player entered. */
    public static void problem(String message, Throwable error) {
        System.err.println("[Swiftboot] " + message + ": " + error);
        write(message, error);
    }

    /** Also shows in the game's own log. */
    public static void info(String message) {
        LOGGER.info(message);
        write(message, null);
    }

    @SuppressWarnings("unchecked")
    private static void write(String message, Throwable error) {
        if (System.getProperties().get("swiftboot.log") instanceof BiConsumer<?, ?> file) {
            ((BiConsumer<String, Throwable>) file).accept(message, error);
        }
    }

    /** Call this on the render thread when the menu shows. Only the first call counts. */
    @SuppressWarnings("unchecked")
    public static void menuShown() {
        if (System.getProperties().remove("swiftboot.graphics") instanceof Consumer<?> next) {
            ((Consumer<String>) next).accept(GlUtil.getRenderer() + ", OpenGL " + GlUtil.getOpenGLVersion());
        }
    }
}
