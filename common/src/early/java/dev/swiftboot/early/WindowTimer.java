package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;
import java.lang.management.ManagementFactory;
import java.util.Locale;

/** Shows the time since Java started in the loader's loading window, which opens long before the game's own. */
final class WindowTimer {
    private static final long START = ManagementFactory.getRuntimeMXBean().getStartTime();

    private WindowTimer() {
    }

    static void show() {
        Hooks.register(Hooks.WINDOW_TEXT, WindowTimer::addTime);
    }

    private static String addTime(String text) {
        long now = System.currentTimeMillis();
        System.getProperties().put(Hooks.WINDOW_TIMER_SHOWN, now);
        long seconds = (now - START) / 1000;
        return text + String.format(Locale.ROOT, "  Time: %d:%02d", seconds / 60, seconds % 60);
    }
}
