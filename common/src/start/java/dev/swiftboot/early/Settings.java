package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class Settings {
    private static final String SKIP_CHECKS = "skipRepeatedCodeChecks";
    private static final String EARLY_MENU = "showMenuEarly";
    private static final String TIMER = "showStartTimer";
    private static final String DLL = "useWindowsDll";
    private static final Set<String> ON_BY_DEFAULT = Set.of(SKIP_CHECKS, EARLY_MENU, DLL);
    private static final String NEW_FILE = """
        # Java checks the code of every mod at each start. When the same mods have already
        # started once, Swiftboot skips these checks until the menu shows.
        # Set this to false to always check everything.
        skipRepeatedCodeChecks=true

        # Shows the main menu while textures and models are still loading. If a launch crashes
        # while loading, the menu waits for everything again until you change your mods.
        # Set this to false to always wait.
        showMenuEarly=true

        # Uses a small DLL that makes Java faster on 64-bit Windows.
        # Set this to false if Minecraft crashes right after you start it.
        useWindowsDll=true

        # Shows how long the start has taken so far, and the total in the main menu.
        showStartTimer=false
        """;

    private final Path file;
    private final Properties values = new Properties();

    Settings(Path file) {
        this.file = file;
        try {
            if (!Files.exists(file)) {
                AtomicFiles.write(file, NEW_FILE.getBytes(StandardCharsets.UTF_8));
            }
            values.load(new StringReader(Files.readString(file)));
        } catch (IOException | IllegalArgumentException e) {
            Log.problem("Could not read the settings, using defaults", e);
        }
    }

    // -Dswiftboot.earlyMenu=true or false replaces the setting for a single launch.
    boolean showsMenuEarly() {
        String setting = System.getProperty("swiftboot.earlyMenu");
        return setting == null ? isOn(EARLY_MENU) : !setting.trim().equalsIgnoreCase("false");
    }

    boolean showsTimer() {
        return isOn(TIMER);
    }

    boolean skipsRepeatedCodeChecks() {
        return isOn(SKIP_CHECKS);
    }

    boolean usesDll() {
        return isOn(DLL);
    }

    /** For the log. */
    String describe() {
        return Stream.of(SKIP_CHECKS, EARLY_MENU, DLL, TIMER).map(name -> name + "=" + isOn(name)).collect(Collectors.joining(", "));
    }

    /** Lets the game read the settings, and its settings screen change them. */
    void openToGame() {
        Hooks.put(Hooks.IS_SETTING_ON, (Predicate<String>) this::isOn);
        Hooks.put(Hooks.CHANGE_SETTING, (BiConsumer<String, Boolean>) this::change);
    }

    private boolean isOn(String name) {
        String value = values.getProperty(name, "").trim();
        return ON_BY_DEFAULT.contains(name) ? !value.equalsIgnoreCase("false") : value.equalsIgnoreCase("true");
    }

    // keeps the comments and everything else in the file
    private void change(String name, boolean on) {
        String line = name + "=" + on;
        try {
            String text = AtomicFiles.readOrEmpty(file);
            Matcher current = Pattern.compile("^[ \\t]*" + name + "[ \\t]*[=:].*$", Pattern.MULTILINE).matcher(text);
            String changed = current.find() ? current.replaceAll(line) : text + "\n" + line + "\n";
            AtomicFiles.write(file, changed.getBytes(StandardCharsets.UTF_8));
            values.setProperty(name, String.valueOf(on));
        } catch (IOException e) {
            Log.problem("Could not save the settings", e);
        }
    }
}
