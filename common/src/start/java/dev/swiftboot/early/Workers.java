package dev.swiftboot.early;

import dev.swiftboot.agent.Log;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runs tasks with the context class loader of the thread that starts them. Transformers of other mods can depend on it:
 * Fallen Lib looks for its own classes there. Idle threads time out.
 */
public final class Workers implements Executor {
    @FunctionalInterface
    interface Task {
        void run() throws Exception;
    }

    private final ThreadPoolExecutor threads;

    Workers() {
        this("swiftboot", Math.max(2, Math.min(6, Runtime.getRuntime().availableProcessors() - 2)));
    }

    public Workers(String name, int count) {
        AtomicInteger number = new AtomicInteger();
        threads = new ThreadPoolExecutor(count, count, 2, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
            Thread thread = new Thread(task, name + "-" + number.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        threads.allowCoreThreadTimeOut(true);
    }

    @Override
    public void execute(Runnable task) {
        start(task::run);
    }

    void start(Task task) {
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        threads.execute(() -> {
            Thread.currentThread().setContextClassLoader(context);
            try {
                task.run();
            } catch (Throwable error) {
                Log.problem("Background task failed", error);
            }
        });
    }
}
