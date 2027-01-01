package dev.swiftboot.game.menu;

import dev.swiftboot.game.InstalledMods;
import java.util.ArrayList;
import java.util.List;

/** Tells the early code how far the start is, and runs work that waits for the menu. */
public final class StartProgress {
    private static final List<Runnable> AFTER_MENU = new ArrayList<>();
    private static boolean failed;
    private static boolean shown;

    private StartProgress() {
    }

    public static void failed() {
        failed = true;
        runHook("swiftboot.failed");
    }

    /** For work that would only slow down loading. */
    public static void runAfterMenu(Runnable step) {
        synchronized (AFTER_MENU) {
            if (!shown) {
                AFTER_MENU.add(step);
                return;
            }
        }
        step.run();
    }

    public static boolean isMenuShown() {
        synchronized (AFTER_MENU) {
            return shown;
        }
    }

    public static void menuShown() {
        runHook("swiftboot.menuShown");
        synchronized (AFTER_MENU) {
            shown = true;
        }
        AFTER_MENU.forEach(Runnable::run);
        AFTER_MENU.clear();
        if (!EarlyMenu.isLoading()) {
            loaded();
        }
    }

    static void loaded() {
        if (failed) {
            return;
        }
        if (InstalledMods.hasErrors()) {
            failed();
        } else {
            runHook("swiftboot.loaded");
        }
    }

    private static void runHook(String step) {
        if (System.getProperties().remove(step) instanceof Runnable next) {
            next.run();
        }
    }
}
