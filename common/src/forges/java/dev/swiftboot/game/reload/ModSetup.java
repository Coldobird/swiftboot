package dev.swiftboot.game.reload;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mods register models during their setup, which runs while model files are loaded. Without Swiftboot the files usually
 * take longer. If the setup does, models are missing or the game crashes. Only the first reload runs it.
 */
public final class ModSetup {
    private static final Logger LOGGER = LoggerFactory.getLogger("swiftboot");
    // a mod's setup could be waiting for the models
    private static final long LONGEST_WAIT = 60;

    private static final CompletableFuture<Void> SETUP = new CompletableFuture<>();
    private static volatile boolean begun;

    private ModSetup() {
    }

    public static void begin() {
        begun = true;
    }

    public static void finish() {
        SETUP.complete(null);
    }

    public static void await() {
        // part of the setup runs on the render thread
        if (!begun || Minecraft.getInstance().isSameThread()) {
            return;
        }
        try {
            SETUP.get(LONGEST_WAIT, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            if (SETUP.complete(null)) {
                LOGGER.warn("Loading models before the mods' setup is done, it takes too long");
            }
        } catch (InterruptedException | ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }
}
