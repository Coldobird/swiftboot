package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;
import java.nio.file.Path;

/** What every loader starts with: the log, the settings, and what only depends on them. */
record SharedStart(StartLog log, Settings settings, InstalledMods installed) {
    static Path cacheIn(Path game) {
        return game.resolve(".cache/swiftboot");
    }

    /**
     * Has to come before anything that adds to the hooks, because it replaces some of them.
     *
     * @param versions of Swiftboot and what it runs on, for the log
     */
    static SharedStart begin(Path game, String versions) {
        StartLog log = StartLog.begin(game, versions);
        Settings settings = new Settings(game.resolve("config/swiftboot.properties"));
        settings.openToGame();
        Log.write("Settings: " + settings.describe());
        InstalledMods installed = new InstalledMods(game);
        if (settings.skipsRepeatedCodeChecks()) {
            new BytecodeChecks(cacheIn(game).resolve("checked-mods.txt"), installed).begin();
        }
        if (settings.showsMenuEarly()) {
            new EarlyMenuSafety(cacheIn(game).resolve("early-menu-unfinished.txt"), installed).begin();
        }
        return new SharedStart(log, settings, installed);
    }

    /** Call this after loading the DLL, it knows more about Windows. */
    void logUntilLoaded() {
        log.describeWindows();
        log.stepWhenMenuShows();
        LaunchHooks.whenLoaded(log::finish);
        LaunchHooks.when(Hooks.FAILED, () -> log.step("Minecraft or a mod failed to load"));
    }
}
