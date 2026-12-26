package dev.swiftboot.early;

final class Warmup {
    private Warmup() {
    }

    static void start(String name, Runnable work) {
        Thread thread = new Thread(() -> {
            try {
                work.run();
            } catch (Throwable e) {
                System.err.println("[Swiftboot] Skipped " + name + " warm-up: " + e);
            }
        }, "Swiftboot " + name);
        thread.setDaemon(true);
        thread.start();
    }
}
