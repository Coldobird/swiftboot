package dev.swiftboot.early;

import dev.swiftboot.agent.Log;

public final class Background {
    private Background() {
    }

    public static void start(String name, Runnable work) {
        Thread thread = new Thread(() -> {
            try {
                work.run();
            } catch (Throwable e) {
                Log.problem("Background work failed: " + name, e);
            }
        }, "Swiftboot " + name);
        thread.setDaemon(true);
        thread.start();
    }
}
