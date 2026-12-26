package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;

import dev.swiftboot.agent.Hooks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Simulates launches that end at different points. */
public final class EarlyMenuSafetyTest {
    private enum End { BEFORE_THE_MENU, CRASH_WHILE_LOADING, LOADED }

    private final Path game;

    private EarlyMenuSafetyTest(Path game) {
        this.game = game;
    }

    public static void main(String[] args) throws Exception {
        Path game = Files.createTempDirectory("earlymenu");
        try {
            new EarlyMenuSafetyTest(game).run();
        } finally {
            deleteFolder(game);
        }
    }

    private void run() throws IOException {
        install("a.jar", "a");
        start(true, End.LOADED, "first start");
        start(true, End.BEFORE_THE_MENU, "after a good start");
        start(true, End.CRASH_WHILE_LOADING, "after an end before the menu");
        createSettings();
        start(false, End.LOADED, "after a crash");
        start(false, End.LOADED, "still the same mods");
        install("a.jar", "newer");
        start(true, End.LOADED, "mod updated");
        start(true, End.LOADED, "after the update");
        System.out.println("OK: early menu stays off after an unfinished start until the mods change");
    }

    @SuppressWarnings("unchecked")
    private void start(boolean early, End end, String when) {
        new EarlyMenuSafety(game.resolve(".cache/unfinished.txt"), new InstalledMods(game)).begin();
        Consumer<Boolean> risk = (Consumer<Boolean>) System.getProperties().remove(Hooks.EARLY_MENU_RISK);
        check(early == (risk != null), when);
        if (risk != null && end != End.BEFORE_THE_MENU) {
            risk.accept(true);
            if (end == End.LOADED) {
                risk.accept(false);
            }
        }
    }

    // the first launch creates these
    private void createSettings() throws IOException {
        Files.createDirectories(game.resolve("config"));
        Files.writeString(game.resolve("config/a.mixin.properties"), "option=true");
        Files.createDirectories(game.resolve("mods/.connector"));
        Files.writeString(game.resolve("mods/.connector/a.jar"), "a");
    }

    private void install(String mod, String content) throws IOException {
        Files.createDirectories(game.resolve("mods"));
        Files.writeString(game.resolve("mods").resolve(mod), content);
    }
}
