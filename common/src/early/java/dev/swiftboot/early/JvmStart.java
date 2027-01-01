package dev.swiftboot.early;

import dev.swiftboot.agent.Agent;
import dev.swiftboot.agent.Log;
import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Only used if the player adds the jar as "-javaagent". The mod loader opens every library and mod once before any
 * mod can run, and this speeds that up too.
 */
public final class JvmStart {
    private JvmStart() {
    }

    public static void premain(String arguments, Instrumentation instrumentation) {
        Path game = Path.of("").toAbsolutePath();
        if (Startup.isDisabled() || !Files.isDirectory(game.resolve("mods"))) {
            return;
        }
        if (new Settings(game.resolve("config/swiftboot.properties")).usesDll()) {
            NativeCode.beginEarly(SharedStart.cacheIn(game));
        }
        try {
            ConcurrentFileSystems.enable();
            Agent.beforeModLoader(instrumentation);
        } catch (Throwable error) {
            Log.problem("Could not enable parallel jar opening", error);
        }
    }
}
