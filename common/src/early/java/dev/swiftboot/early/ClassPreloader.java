package dev.swiftboot.early;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

/** Records the classes a launch loads so the next one can load them on all cores. They are not initialized. */
final class ClassPreloader {
    private static final int CHANGED_THREADS = 2;

    private final CachedList cache;
    private final Predicate<String> unchanged;
    private final Collection<String> loaded = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean started = new AtomicBoolean();
    private volatile boolean recording = true;

    ClassPreloader(CachedList cache, Predicate<String> unchanged) {
        this.cache = cache;
        this.unchanged = unchanged;
    }

    void loaded(ClassLoader loader, String name) {
        if (recording) {
            loaded.add(name);
        }
        if (ClassLoading.FIRST_CLASSES.contains(name) && started.compareAndSet(false, true)) {
            begin(loader);
        }
    }

    private void begin(ClassLoader loader) {
        List<String> recorded = cache.read();
        if (recorded.isEmpty()) {
            return;
        }
        recording = false;
        List<String> names;
        try {
            // The Impossible Library moves its classes from a parent loader to this one while we run. Loaded too early,
            // they stay in the parent and can't find the game.
            names = recorded.stream().filter(new OwnPackages(loader)::contain).toList();
        } catch (ReflectiveOperationException | RuntimeException error) {
            System.err.println("[Swiftboot] Could not load classes early: " + error);
            return;
        }
        // transforming is single-threaded, and more threads waiting for it would only slow the game down
        List<String> changed = names.stream().filter(name -> !unchanged.test(name)).toList();
        List<String> others = names.stream().filter(unchanged).toList();
        AtomicInteger nextChanged = new AtomicInteger();
        AtomicInteger next = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        int count = Math.max(1, Runtime.getRuntime().availableProcessors() - 2);
        AtomicInteger running = new AtomicInteger(count);
        long start = System.nanoTime();
        for (int i = 0; i < count; i++) {
            boolean startsWithChanged = i < CHANGED_THREADS;
            Warmup.start("classes " + i, () -> {
                if (startsWithChanged) {
                    load(changed, nextChanged, loader, failed);
                }
                load(others, next, loader, failed);
                if (running.decrementAndGet() == 0) {
                    long millis = (System.nanoTime() - start) / 1_000_000;
                    System.err.println("[Swiftboot] Loaded " + (names.size() - failed.get()) + " classes early in " + millis + " ms, failed " + failed);
                }
            });
        }
    }

    private static void load(List<String> names, AtomicInteger next, ClassLoader loader, AtomicInteger failed) {
        for (int index; (index = next.getAndIncrement()) < names.size(); ) {
            try {
                Class.forName(names.get(index), false, loader);
            } catch (Throwable e) {
                // the game gets the same error if it needs this class
                failed.incrementAndGet();
            }
        }
    }

    void save() {
        if (recording) {
            recording = false;
            try {
                cache.write(loaded);
            } catch (IOException e) {
                System.err.println("[Swiftboot] Could not save the class list: " + e);
            }
        }
    }
}
