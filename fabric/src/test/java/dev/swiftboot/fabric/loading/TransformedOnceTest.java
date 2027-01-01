package dev.swiftboot.fabric.loading;

import static dev.swiftboot.TestUtil.check;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/** Plays the game and the thread that is ahead of it, both going through the same classes. */
public final class TransformedOnceTest {
    private static final int CLASSES = 3000;

    // like in Mixin, which has it while it loads classes of mods
    private final Object lock = new Object();
    private final Map<String, AtomicInteger> transformed = new ConcurrentHashMap<>();
    private final Map<String, Boolean> reported = new ConcurrentHashMap<>();
    private final TransformedOnce transformer = new TransformedOnce(mixin(), limits(), reported::put, null);

    public static void main(String[] args) throws Exception {
        new TransformedOnceTest().run();
        new TransformedOnceTest().loadWhileMixinWorks();
        new TransformedOnceTest().loadAndPrepareAtOnce();
        System.out.println("OK: " + CLASSES + " classes transformed once each, by whichever thread came first");
    }

    private void run() throws InterruptedException {
        List<Throwable> errors = new ArrayList<>();
        Thread ahead = new Thread(() -> {
            for (int i = 0; i < CLASSES; i++) {
                String name = name(i);
                try {
                    transformer.prepare(name, false, () -> bytes(name));
                } catch (IllegalStateException e) {
                    check(name.startsWith("broken") && e.getMessage().equals(name), "unexpected " + e);
                }
            }
        });
        ahead.setUncaughtExceptionHandler((thread, error) -> errors.add(error));
        ahead.start();
        for (int i = CLASSES - 1; i >= 0; i--) {
            loadLikeTheGame(name(i));
        }
        ahead.join();
        check(errors.isEmpty(), "the thread ahead failed: " + errors);
        transformed.forEach((name, count) -> check(count.get() == 1 || name.startsWith("broken"), name + " was transformed " + count + " times"));
        check(reported.size() == 2 * CLASSES / 3, "classes that loaded: " + reported.size());

        byte[] again = transformer.transformClassBytes("changed0", "changed0", bytes("changed0"));
        check(text(again).equals("mixed changed0"), "a class that failed to load gets another try");
        int attempts = transformed.get("broken2").get();
        loadLikeTheGame("broken2");
        check(transformed.get("broken2").get() == attempts + 1, "the game gets the failure of another try");
        transformer.transformClassBytes("left alone", "left alone", bytes("left alone"));
        check(!transformed.containsKey("left alone"), "Mixin gets a class that it doesn't change");
        check(transformer.transformClassBytes("generated", "generated", null) == null, "classes without a file stay with Mixin");
    }

    private void loadWhileMixinWorks() throws InterruptedException {
        Thread ahead = new Thread(() -> transformer.prepare("changed", true, () -> bytes("changed")));
        ahead.setDaemon(true);
        Thread game = new Thread(() -> {
            synchronized (lock) {
                ahead.start();
                while (ahead.getState() != Thread.State.BLOCKED) {
                    Thread.onSpinWait();
                }
                loadLikeTheGame("changed");
            }
        });
        game.setDaemon(true);
        game.start();
        game.join(10_000);
        check(!game.isAlive(), "the game and the thread ahead wait for each other");
    }

    private void loadAndPrepareAtOnce() throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            String name = "changed" + i;
            Thread ahead = new Thread(() -> transformer.prepare(name, true, () -> bytes(name)));
            Thread game = new Thread(() -> loadLikeTheGame(name));
            synchronized (lock) {
                for (Thread thread : List.of(ahead, game)) {
                    thread.setDaemon(true);
                    thread.start();
                    while (thread.getState() != Thread.State.BLOCKED) {
                        Thread.onSpinWait();
                    }
                }
            }
            game.join(10_000);
            check(!game.isAlive(), "both wait for each other when they begin at once");
        }
    }

    private TransformedOnce.Limits limits() {
        return new TransformedOnce.Limits() {
            @Override
            public boolean leavesAlone(String name) {
                return name.equals("left alone");
            }

            @Override
            public boolean canGenerate(String name) {
                return name.startsWith("generated");
            }

            @Override
            public Object lock() {
                return lock;
            }
        };
    }

    private void loadLikeTheGame(String name) {
        byte[] original = bytes(name);
        byte[] result;
        try {
            result = transformer.transformClassBytes(name, name, original);
        } catch (IllegalStateException e) {
            check(name.startsWith("broken") && e.getMessage().equals(name), "unexpected " + e);
            return;
        }
        boolean changed = name.startsWith("changed");
        check(changed ? text(result).equals("mixed " + name) : result == original, name + " became " + text(result));
        check(reported.get(name) == changed, name + " was reported wrongly");
    }

    private static String name(int number) {
        return List.of("changed", "same", "broken").get(number % 3) + number;
    }

    private IMixinTransformer mixin() {
        return (IMixinTransformer) Proxy.newProxyInstance(
            TransformedOnceTest.class.getClassLoader(),
            new Class<?>[] {IMixinTransformer.class},
            (proxy, method, arguments) -> {
                String name = (String) arguments[0];
                byte[] original = (byte[]) arguments[2];
                if (original == null) {
                    return null;
                }
                synchronized (lock) {
                    transformed.computeIfAbsent(name, key -> new AtomicInteger()).incrementAndGet();
                }
                if (name.startsWith("broken")) {
                    throw new IllegalStateException(name);
                }
                return name.startsWith("changed") ? bytes("mixed " + name) : original;
            });
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
