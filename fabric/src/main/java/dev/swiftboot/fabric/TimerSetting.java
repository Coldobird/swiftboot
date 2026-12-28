package dev.swiftboot.fabric;

import dev.swiftboot.agent.Hooks;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.Predicate;

/** The only setting on Fabric, whether the start timer shows. */
final class TimerSetting {
    private static final String NAME = "showStartTimer";
    private static final String NEW_FILE = """
        # Shows how long the start has taken so far, and the total in the main menu.
        showStartTimer=false
        """;

    private TimerSetting() {
    }

    static void read(Path file) {
        Properties values = new Properties();
        try {
            if (!Files.exists(file)) {
                Files.writeString(file, NEW_FILE);
            }
            values.load(new StringReader(Files.readString(file)));
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[Swiftboot] Could not read the settings, using defaults: " + e);
        }
        boolean on = values.getProperty(NAME, "false").trim().equalsIgnoreCase("true");
        Hooks.put(Hooks.IS_SETTING_ON, (Predicate<String>) name -> on && name.equals(NAME));
    }
}
