package dev.swiftboot.game;

import static dev.swiftboot.TestUtil.check;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ParallelResultsTest {
    private static final int KEYS = 2000;

    public static void main(String[] args) throws Exception {
        List<Object> keys = new ArrayList<>();
        for (int i = 0; i < KEYS; i++) {
            keys.add(new String("same text"));
        }
        Set<Integer> worked = ConcurrentHashMap.newKeySet();
        ParallelResults<Object, Integer> results = new ParallelResults<>(keys, key -> {
            int identity = position(keys, key);
            check(worked.add(identity), "worked twice on " + identity);
            switch (identity % 4) {
                case 1 -> throw new IOException("io " + identity);
                case 2 -> throw new IllegalArgumentException("argument " + identity);
                case 3 -> throw new StackOverflowError("error " + identity);
                default -> {
                    return identity;
                }
            }
        });
        for (int i = 0; i < KEYS; i++) {
            check(results.contains(keys.get(i)), "missing " + i);
            String expected = switch (i % 4) {
                case 1 -> "java.io.IOException: io " + i;
                case 2 -> "java.lang.IllegalArgumentException: argument " + i;
                case 3 -> "java.lang.StackOverflowError: error " + i;
                default -> "" + i;
            };
            String actual;
            try {
                actual = results.take(keys.get(i)).toString();
            } catch (Exception | StackOverflowError e) {
                actual = e.toString();
            }
            check(expected.equals(actual), expected + " but got " + actual);
            check(!results.contains(keys.get(i)), "still there: " + i);
        }
        check(!results.contains("same text"), "found an unknown key");
        System.out.println("OK: " + KEYS + " keys returned their own result or exception");
    }

    private static int position(List<Object> keys, Object key) {
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i) == key) {
                return i;
            }
        }
        throw new AssertionError("unknown key");
    }
}
