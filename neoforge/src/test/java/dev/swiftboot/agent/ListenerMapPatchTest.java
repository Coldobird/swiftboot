package dev.swiftboot.agent;

import static dev.swiftboot.TestUtil.check;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

public final class ListenerMapPatchTest {
    private static final String NAME = "net.neoforged.bus.LockHelper";
    private static final int KEYS = 6000;

    public static void main(String[] args) throws Exception {
        ListenerMapPatchTest test = new ListenerMapPatchTest();
        Class<?> patched = Class.forName(NAME, true, new PatchedClasses(Map.of(NAME, new ListenerMapPatch())));
        long original = test.fill(Class.forName(NAME), "withHashMap");
        long fast = test.fill(patched, "withHashMap");
        test.fill(patched, "withIdentityHashMap");
        System.out.printf("OK: %d listeners kept their first value on 4 threads. original %d ms, patched %d ms%n", KEYS, original, fast);
    }

    private long fill(Class<?> type, String kind) throws Exception {
        Object map = type.getMethod(kind).invoke(null);
        Method add = type.getMethod("computeIfAbsent", Object.class, Function.class);
        Method get = type.getMethod("get", Object.class);
        Method contains = type.getMethod("containsKey", Object.class);
        Integer[] keys = new Integer[KEYS];
        for (int i = 0; i < KEYS; i++) {
            keys[i] = i;
        }
        Map<Integer, Object> firstSeen = new ConcurrentHashMap<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread[] threads = new Thread[4];
        long start = System.nanoTime();
        for (int t = 0; t < threads.length; t++) {
            int offset = t * 7;
            threads[t] = new Thread(() -> {
                try {
                    for (int i = 0; i < KEYS; i++) {
                        Integer key = keys[(i + offset) % KEYS];
                        Object value = add.invoke(map, key, (Function<Object, Object>) k -> new Object());
                        Object earlier = firstSeen.putIfAbsent(key, value);
                        check(earlier == null || earlier == value, "two values for " + key);
                        check(i % 500 != 0 || get.invoke(map, key) == value, "get after adding " + key);
                    }
                } catch (Throwable error) {
                    failure.set(error);
                }
            });
            threads[t].start();
        }
        for (Thread thread : threads) {
            thread.join();
        }
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
        long millis = (System.nanoTime() - start) / 1_000_000;
        for (Integer key : keys) {
            check(get.invoke(map, key) == firstSeen.get(key), "final value of " + key);
        }
        check(!(boolean) contains.invoke(map, (Object) Integer.valueOf(-1)), "unknown key");
        return millis;
    }
}
