package dev.swiftboot.early;

import dev.swiftboot.agent.Log;

final class Warmup {
    private Warmup() {
    }

    static void start(String name, Runnable work) {
        Thread thread = new Thread(() -> {
            try {
                work.run();
            } catch (Throwable e) {
                Log.problem("Skipped " + name + " warm-up", e);
            }
        }, "Swiftboot " + name);
        thread.setDaemon(true);
        thread.start();
    }
}
