package dev.swiftboot.early;

import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Idle threads time out. */
final class Workers implements Executor {
    @FunctionalInterface
    interface Task {
        void run() throws Exception;
    }

    private final ThreadPoolExecutor threads;

    Workers() {
        int count = Math.max(2, Math.min(6, Runtime.getRuntime().availableProcessors() - 2));
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        AtomicInteger number = new AtomicInteger();
        threads = new ThreadPoolExecutor(count, count, 2, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
            Thread thread = new Thread(task, "swiftboot-" + number.incrementAndGet());
            thread.setDaemon(true);
            thread.setContextClassLoader(context);
            return thread;
        });
        threads.allowCoreThreadTimeOut(true);
    }

    @Override
    public void execute(Runnable task) {
        start(task::run);
    }

    void start(Task task) {
        threads.execute(() -> {
            try {
                task.run();
            } catch (Throwable error) {
                System.err.println("[Swiftboot] Background task failed: " + error);
            }
        });
    }
}
