package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;

import dev.swiftboot.agent.Hooks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** Reads and changes the settings file, also the way the settings screen does. */
public final class SettingsTest {
    private final Path file;

    private SettingsTest(Path file) {
        this.file = file;
    }

    public static void main(String[] args) throws IOException {
        Path game = Files.createTempDirectory("settings");
        try {
            new SettingsTest(game.resolve("config/swiftboot.properties")).run();
        } finally {
            deleteFolder(game);
        }
    }

    private void run() throws IOException {
        checkDefaults("without a file");
        checkDefaults("in the written file");
        Files.writeString(file, "");
        checkDefaults("in an empty file");
        changeInGame();
        System.out.println("OK: settings are read, changed and kept");
    }

    private void checkDefaults(String when) {
        Settings settings = new Settings(file);
        check(settings.skipsRepeatedCodeChecks() && settings.showsMenuEarly() && settings.usesDll() && !settings.showsTimer(), "defaults " + when);
    }

    @SuppressWarnings("unchecked")
    private void changeInGame() throws IOException {
        Files.writeString(file, "# my note\r\nskipRepeatedCodeChecks = False\r\nother=1");
        new Settings(file).openToGame();
        Predicate<String> isOn = (Predicate<String>) System.getProperties().get(Hooks.IS_SETTING_ON);
        BiConsumer<String, Boolean> change = (BiConsumer<String, Boolean>) System.getProperties().get(Hooks.CHANGE_SETTING);
        check(System.getProperties().values().stream().allMatch(String.class::isInstance), "mods that list the system properties only find strings");
        check(!isOn.test("skipRepeatedCodeChecks"), "the game sees the setting");
        change.accept("skipRepeatedCodeChecks", true);
        change.accept("showMenuEarly", false);
        change.accept("useWindowsDll", false);
        change.accept("showStartTimer", true);
        check(isOn.test("skipRepeatedCodeChecks") && !isOn.test("showMenuEarly") && !isOn.test("useWindowsDll") && isOn.test("showStartTimer"), "the game sees its changes");
        Settings next = new Settings(file);
        check(next.skipsRepeatedCodeChecks() && !next.showsMenuEarly() && !next.usesDll() && next.showsTimer(), "changes apply to the next launch");
        String text = Files.readString(file);
        check(text.contains("# my note") && text.contains("other=1"), "the rest of the file is kept");
    }
}
