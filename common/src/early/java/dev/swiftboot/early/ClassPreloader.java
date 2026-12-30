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
    private volatile MovedClasses moved;

    ClassPreloader(CachedList cache, Predicate<String> unchanged) {
        this.cache = cache;
        this.unchanged = unchanged;
    }

    /** @param type null if the loader didn't find the class */
    void loaded(ClassLoader loader, String name, Class<?> type) {
        if (recording) {
            loaded.add(name);
            if (moved != null && type != null) {
                moved.loaded(type);
            }
        }
        if (ClassLoading.FIRST_CLASSES.contains(name) && started.compareAndSet(false, true)) {
            begin(loader);
        }
    }

    private void begin(ClassLoader loader) {
        OwnPackages packages;
        try {
            packages = new OwnPackages(loader);
        } catch (ReflectiveOperationException | RuntimeException error) {
            recording = false;
            System.err.println("[Swiftboot] Could not load classes early: " + error);
            return;
        }
        List<String> recorded = cache.read();
        if (recorded.isEmpty()) {
            moved = new MovedClasses(loader, packages);
            return;
        }
        recording = false;
        // also has classes of parent loaders
        List<String> names = recorded.stream().filter(packages::contain).toList();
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
                cache.write(loaded.stream().filter(name -> !moved.contain(name)).toList());
            } catch (IOException e) {
                System.err.println("[Swiftboot] Could not save the class list: " + e);
            }
        }
    }
}
