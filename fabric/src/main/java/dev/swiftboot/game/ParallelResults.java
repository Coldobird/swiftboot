package dev.swiftboot.game;

import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.FutureTask;

/**
 * Runs the work for a list on several threads, for code that then walks the same list in order. {@link #take} returns
 * the result or rethrows the original exception.
 */
public final class ParallelResults<K, V> {
    @FunctionalInterface
    public interface Work<K, V> {
        V apply(K key) throws Exception;
    }

    private final Map<K, FutureTask<V>> pending = new IdentityHashMap<>();

    public ParallelResults(Collection<K> keys, Work<K, V> work) {
        for (K key : keys) {
            if (!pending.containsKey(key)) {
                FutureTask<V> task = new FutureTask<>(() -> work.apply(key));
                pending.put(key, task);
                ForkJoinPool.commonPool().execute(task);
            }
        }
    }

    public boolean contains(Object key) {
        return pending.containsKey(key);
    }

    /** Can only be taken once per key. */
    public V take(Object key) throws Exception {
        FutureTask<V> task = pending.remove(key);
        // no-op if a worker already started it
        task.run();
        try {
            return task.get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof Error error) {
                throw error;
            }
            throw (Exception) e.getCause();
        }
    }
}
