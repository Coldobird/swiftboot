package dev.swiftboot.early;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;
import org.objectweb.asm.tree.ClassNode;

/**
 * Mixin parses thousands of target classes one at a time. They're the same every launch, so parse them on several
 * threads.
 */
final class MixinClassPreloader {
    private static final String SEPARATOR = " ";

    private final CachedList cache;
    private final Executor workers;
    private final ThreadLocal<Boolean> preloading = ThreadLocal.withInitial(() -> false);
    private final Map<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private final Collection<String> requested = new ConcurrentLinkedQueue<>();
    private Map<String, FutureTask<ClassNode>> prepared;
    private boolean finished;

    MixinClassPreloader(CachedList cache, Executor workers) {
        this.cache = cache;
        this.workers = workers;
    }

    /**
     * Replaces getClassNode(String name, boolean transformed, int flags) in Mixin's service. Null = let Mixin do it.
     *
     * @param flags null on Mixin versions without that argument
     */
    ClassNode find(Object service, String name, boolean transformed, Integer flags) throws Throwable {
        if (finished || preloading.get()) {
            return null;
        }
        String call = name + SEPARATOR + transformed + SEPARATOR + flags;
        // every caller gets its own copy, Mixin modifies some of them
        String request = call + SEPARATOR + counts.computeIfAbsent(call, key -> new AtomicInteger()).incrementAndGet();
        requested.add(request);
        FutureTask<ClassNode> task = prepared(service, flags != null).remove(request);
        if (task == null) {
            return null;
        }
        task.run();
        try {
            return task.get();
        } catch (ExecutionException e) {
            return null;
        }
    }

    // control flow only, no stack trace
    private static final class NeedsMixin extends RuntimeException {
        NeedsMixin() {
            super("needs Mixin", null, false, false);
        }
    }

    /**
     * Called when Mixin is asked about a class. Mixin holds a lock while preparing and can be waiting for one of our
     * classes at the same time, so preloading threads must never take that lock.
     */
    void beforeVote(String reason) {
        if (preloading.get() && !"mixin".equals(reason)) {
            throw new NeedsMixin();
        }
    }

    private synchronized Map<String, FutureTask<ClassNode>> prepared(Object service, boolean hasFlags) throws NoSuchMethodException {
        if (prepared != null) {
            return prepared;
        }
        prepared = new ConcurrentHashMap<>();
        Class<?> type = service.getClass();
        Method method = hasFlags ? type.getMethod("getClassNode", String.class, boolean.class, int.class)
            : type.getMethod("getClassNode", String.class, boolean.class);
        for (String request : cache.read()) {
            String[] parts = request.split(SEPARATOR);
            FutureTask<ClassNode> task = new FutureTask<>(() -> {
                preloading.set(true);
                try {
                    boolean transformed = Boolean.parseBoolean(parts[1]);
                    return (ClassNode) (hasFlags ? method.invoke(service, parts[0], transformed, Integer.valueOf(parts[2]))
                        : method.invoke(service, parts[0], transformed));
                } finally {
                    preloading.set(false);
                }
            });
            prepared.put(request, task);
            workers.execute(task);
        }
        return prepared;
    }

    /** The game is starting, from here on classes are requested one at a time. */
    synchronized void finish() {
        if (finished) {
            return;
        }
        finished = true;
        if (prepared != null) {
            System.err.println("[Swiftboot] Mixin asked for " + requested.size() + " classes, unused preloaded classes: " + prepared.size());
            prepared.values().forEach(task -> task.cancel(false));
            prepared = null;
        }
        try {
            List<String> current = List.copyOf(requested);
            if (!current.equals(cache.read())) {
                cache.write(current);
            }
        } catch (IOException e) {
            System.err.println("[Swiftboot] Could not save the mixin class list: " + e);
        }
        requested.clear();
        counts.clear();
    }
}
