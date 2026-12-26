package dev.swiftboot.fabric;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Turns on ModernFix's dynamic resources unless the player set the option. ModernFix reads it when Mixin starts. */
final class ModernFixOptions {
    private static final String OPTION = "mixin.perf.dynamic_resources";
    private static final String PROPERTY = "modernfix.config." + OPTION;

    private ModernFixOptions() {
    }

    static void apply(FabricLoader loader) {
        if (loader.isModLoaded("modernfix") && System.getProperty(PROPERTY) == null
            && !isConfigured(loader.getConfigDir().resolve("modernfix-mixins.properties"))) {
            System.setProperty(PROPERTY, "true");
        }
    }

    private static boolean isConfigured(Path file) {
        if (!Files.exists(file)) {
            return false;
        }
        Properties options = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) {
            options.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
        return options.containsKey(OPTION);
    }
}
