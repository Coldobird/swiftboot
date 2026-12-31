package dev.swiftboot.fabric;

import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.Predicate;

/** The settings that do something on Fabric. */
final class FabricSettings {
    private static final String DLL = "useWindowsDll";
    private static final String TIMER = "showStartTimer";
    private static final String NEW_FILE = """
        # Uses a small DLL that makes Java faster on 64-bit Windows.
        # Set this to false if Minecraft crashes right after you start it.
        useWindowsDll=true

        # Shows how long the start has taken so far, and the total in the main menu.
        showStartTimer=false
        """;

    private final Properties values = new Properties();

    FabricSettings(Path file) {
        try {
            if (!Files.exists(file)) {
                Files.writeString(file, NEW_FILE);
            }
            values.load(new StringReader(Files.readString(file)));
        } catch (IOException | IllegalArgumentException e) {
            Log.problem("Could not read the settings, using defaults", e);
        }
    }

    boolean usesDll() {
        return !values.getProperty(DLL, "true").trim().equalsIgnoreCase("false");
    }

    /** For the log. */
    String describe() {
        return DLL + "=" + usesDll() + ", " + TIMER + "=" + showsTimer();
    }

    private boolean showsTimer() {
        return values.getProperty(TIMER, "false").trim().equalsIgnoreCase("true");
    }

    /** Lets the game see whether the start timer shows. */
    void openToGame() {
        boolean on = showsTimer();
        Hooks.put(Hooks.IS_SETTING_ON, (Predicate<String>) name -> on && name.equals(TIMER));
    }
}
