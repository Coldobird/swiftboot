package dev.swiftboot.early;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

final class Settings {
    private static final String SKIP_CHECKS = "skipRepeatedCodeChecks";
    private static final String EARLY_MENU = "showMenuEarly";
    private static final String DEFAULTS = """
        # Java checks the code of every mod at each start. When the same mods have already
        # started once, Swiftboot skips these checks until the menu shows.
        # Set this to false to always check everything.
        skipRepeatedCodeChecks=true

        # Shows the main menu while textures and models are still loading. If a launch crashes
        # while loading, the menu waits for everything again until you change your mods.
        # Set this to false to always wait.
        showMenuEarly=true
        """;

    private final Properties values = new Properties();

    Settings(Path file) {
        try {
            if (!Files.exists(file)) {
                AtomicFiles.write(file, DEFAULTS.getBytes(StandardCharsets.UTF_8));
            }
            values.load(new StringReader(Files.readString(file)));
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[Swiftboot] Could not read the settings, using defaults: " + e);
        }
    }

    // -Dswiftboot.earlyMenu=true or false replaces the setting for a single launch.
    boolean showsMenuEarly() {
        String setting = System.getProperty("swiftboot.earlyMenu", values.getProperty(EARLY_MENU, "true"));
        return !setting.trim().equalsIgnoreCase("false");
    }

    boolean skipsRepeatedCodeChecks() {
        return !values.getProperty(SKIP_CHECKS, "true").trim().equalsIgnoreCase("false");
    }
}
