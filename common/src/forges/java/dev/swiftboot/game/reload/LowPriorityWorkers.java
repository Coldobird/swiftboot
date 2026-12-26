package dev.swiftboot.game.reload;

import dev.swiftboot.game.menu.EarlyMenu;
import dev.swiftboot.game.menu.MenuListener;
import dev.swiftboot.game.menu.StartProgress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.server.packs.resources.PreparableReloadListener;

/**
 * Startup waits for the block textures, then for the thread that bakes models. Until the textures are done, other mods
 * prepare at low priority.
 */
public final class LowPriorityWorkers {
    // "below normal" on Windows
    private static final int LOW_PRIORITY = 3;
    // runs the mods' setup, part of it on the render thread
    private static final String MOD_LOADER = ".client.loading.ClientModLoader";
    private static LowPriorityWorkers current;

    private final List<Thread> threads = new CopyOnWriteArrayList<>();
    private final ForkJoinPool workers;
    private volatile int priority = LOW_PRIORITY;

    private LowPriorityWorkers() {
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        workers = new ForkJoinPool(Runtime.getRuntime().availableProcessors(), pool -> {
            ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
            thread.setName("Swiftboot worker " + threads.size());
            thread.setContextClassLoader(context);
            threads.add(thread);
            thread.setPriority(priority);
            return thread;
        }, null, true);
    }

    public static synchronized void begin(List<PreparableReloadListener> listeners) {
        if (current != null || EarlyMenu.isStarting() || StartProgress.isMenuShown()) {
            return;
        }
        if (listeners.stream().anyMatch(ModelManager.class::isInstance)) {
            current = new LowPriorityWorkers();
            StartProgress.runAfterMenu(LowPriorityWorkers::finish);
        }
    }

    public static synchronized Executor workersFor(PreparableReloadListener listener, Executor defaultExecutor) {
        PreparableReloadListener unwrapped = listener instanceof MenuListener early ? early.listener() : listener;
        if (current == null || unwrapped instanceof ModelManager || unwrapped.getClass().getName().contains(MOD_LOADER)) {
            return defaultExecutor;
        }
        return current.workers;
    }

    /**
     * Lets the listeners before the model manager finish while models are being baked, when the render thread is
     * idle. Vanilla waits for everything so a failed reload keeps the old resources, but at startup there are none.
     */
    public static synchronized List<PreparableReloadListener> finishEarly(List<PreparableReloadListener> listeners) {
        if (current == null || listeners.stream().noneMatch(ModelManager.class::isInstance)) {
            return listeners;
        }
        List<PreparableReloadListener> ordered = new ArrayList<>(listeners);
        CompletableFuture<?> previous = CompletableFuture.completedFuture(null);
        for (int i = 0; !(listeners.get(i) instanceof ModelManager); i++) {
            MenuListener early = new MenuListener(listeners.get(i), previous);
            previous = early.finished();
            ordered.set(i, early);
        }
        return ordered;
    }

    public static synchronized void raisePriority() {
        if (current != null) {
            current.priority = Thread.NORM_PRIORITY;
            current.threads.forEach(thread -> thread.setPriority(Thread.NORM_PRIORITY));
        }
    }

    // idle threads time out by themselves
    private static synchronized void finish() {
        current = null;
    }
}
