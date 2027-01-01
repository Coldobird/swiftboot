package dev.swiftboot.fabric.loading;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.BiConsumer;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/**
 * Lets another thread transform a class before the game asks for it. Whoever comes first does it, the other one gets the
 * result, because Mixin can't apply its changes to a class twice.
 */
final class TransformedOnce extends ForwardingTransformer {
    private static final byte[] UNCHANGED = {};
    private static final FutureTask<byte[]> STAYS_UNCHANGED = finished(UNCHANGED);
    // the class is loaded, or failed to and gets another try
    private static final FutureTask<byte[]> USED = finished(null);

    private final Map<String, FutureTask<byte[]>> results = new ConcurrentHashMap<>();
    private final Map<String, byte[]> generated = new ConcurrentHashMap<>();
    // null if nothing is recorded
    private final BiConsumer<String, Boolean> onTransformed;
    // null if nothing is recorded
    private final Changes changes;
    private final Limits limits;

    /**
     * What the transformer never does. Mixin has a lock for everything, and mods load classes while they have that lock. Two
     * threads that need the same class then wait for each other, unless the one without the lock can do without Mixin.
     */
    interface Limits {
        Limits UNKNOWN = new Limits() {
            @Override
            public boolean leavesAlone(String name) {
                return false;
            }

            @Override
            public boolean canGenerate(String name) {
                return true;
            }

            @Override
            public Object lock() {
                return this;
            }
        };

        /** Whether this class is sure to stay as it is. */
        boolean leavesAlone(String name);

        /** Whether this could be a class without a file. */
        boolean canGenerate(String name);

        /** Mixin works on one class at a time while this is locked. Newer versions lock the transformer first, so always do the same. */
        Object lock();
    }

    /** Gets what Mixin made, from any thread. */
    interface Changes {
        void changed(String name, byte[] type);

        void generated(String name, byte[] type);
    }

    /** @param onTransformed null, or gets the name of each class that is about to be loaded, and whether it was changed */
    TransformedOnce(IMixinTransformer mixin, Limits limits, BiConsumer<String, Boolean> onTransformed, Changes changes) {
        super(mixin);
        this.onTransformed = onTransformed;
        this.changes = changes;
        this.limits = limits;
    }

    static boolean isMixin(IMixinTransformer transformer) {
        return transformer.getClass().getName().equals("org.spongepowered.asm.mixin.transformer.MixinTransformer");
    }

    // recording one of them would need classes that are still loading
    private static boolean isOwn(String name) {
        return name.startsWith("dev.swiftboot.");
    }

    @Override
    public byte[] transformClassBytes(String name, String transformedName, byte[] original) {
        if (original == null) {
            byte[] ready = generated.remove(name);
            if (ready != null) {
                return ready;
            }
            if (!limits.canGenerate(name)) {
                return null;
            }
            byte[] created = super.transformClassBytes(name, transformedName, null);
            if (created != null && changes != null) {
                changes.generated(name, created);
            }
            return created;
        }
        FutureTask<byte[]> task = isOwn(name) ? results.getOrDefault(name, USED) : transform(name, () -> original);
        if (task == USED) {
            return super.transformClassBytes(name, transformedName, original);
        }
        byte[] result = resultOf(name, task);
        results.put(name, USED);
        byte[] type = result == UNCHANGED ? original : result;
        if (onTransformed == null || isOwn(name)) {
            return type;
        }
        onTransformed.accept(name, result != UNCHANGED);
        return LambdaRecorder.recorded(type);
    }

    /** Takes over what an earlier start made of a class. */
    void use(String name, byte[] type) {
        results.putIfAbsent(name, finished(type));
    }

    void useGenerated(Map<String, byte[]> types) {
        generated.putAll(types);
    }

    /**
     * Writes classes for some of a prepared class's lambdas. Does nothing if the class has been loaded in the meantime.
     *
     * @param wanted see {@link LambdaClasses#key}
     * @return the names of the new classes
     */
    Set<String> writeLambdas(String name, Set<String> wanted, Callable<byte[]> original) throws Exception {
        FutureTask<byte[]> task = results.get(name);
        if (task == null || task == USED) {
            return Set.of();
        }
        byte[] type = resultOf(name, task);
        LambdaClasses.Result result = LambdaClasses.write(type == UNCHANGED ? original.call() : type, wanted);
        generated.putAll(result.lambdas());
        if (result.lambdas().isEmpty() || !results.replace(name, task, finished(result.type()))) {
            generated.keySet().removeAll(result.lambdas().keySet());
            return Set.of();
        }
        return result.lambdas().keySet();
    }

    /**
     * Must not be called while loading a class: Mixin's lock and the lock of a class could then wait for each other.
     *
     * @param changedBefore whether the last start changed this class
     */
    void prepare(String name, boolean changedBefore, Callable<byte[]> original) {
        if (results.containsKey(name)) {
            return;
        }
        if (!changedBefore && limits.leavesAlone(name)) {
            results.putIfAbsent(name, STAYS_UNCHANGED);
            return;
        }
        // without these locks, a thread that has one could wait for a class that this one has only begun
        synchronized (mixin) {
            synchronized (limits.lock()) {
                FutureTask<byte[]> task = transform(name, original);
                // otherwise the game has begun with it and waits for these locks
                if (task.isDone()) {
                    resultOf(name, task);
                }
            }
        }
    }

    private FutureTask<byte[]> transform(String name, Callable<byte[]> original) {
        FutureTask<byte[]> task = new FutureTask<>(() -> {
            byte[] before = original.call();
            byte[] after = before == null ? null : RedirectedCalls.in(limits.leavesAlone(name) ? before : super.transformClassBytes(name, name, before));
            if (Arrays.equals(before, after)) {
                return UNCHANGED;
            }
            if (changes != null) {
                changes.changed(name, after);
            }
            return after;
        });
        FutureTask<byte[]> earlier = results.putIfAbsent(name, task);
        if (earlier != null) {
            return earlier;
        }
        task.run();
        return task;
    }

    private byte[] resultOf(String name, FutureTask<byte[]> task) {
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    return task.get();
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        } catch (ExecutionException e) {
            // the next try could work
            results.remove(name, task);
            if (e.getCause() instanceof RuntimeException error) {
                throw error;
            }
            if (e.getCause() instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(e.getCause());
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static FutureTask<byte[]> finished(byte[] result) {
        FutureTask<byte[]> task = new FutureTask<>(() -> result);
        task.run();
        return task;
    }
}
