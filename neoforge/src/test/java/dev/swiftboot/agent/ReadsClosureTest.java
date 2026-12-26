package dev.swiftboot.agent;

import java.util.*;

/** Compares ReadsClosure with the loop from java.lang.module.Resolver (JDK 21). */
public final class ReadsClosureTest {
    public static void main(String[] args) {
        Random random = new Random(7);
        for (int round = 0; round < 300; round++) {
            int size = 1 + random.nextInt(40);
            Map<Object, Set<Object>> reads = graph(random, size, random.nextDouble());
            Map<Object, Set<Object>> transitive = graph(random, size + 5, random.nextDouble() * 0.2);
            Map<Object, Set<Object>> expected = copy(reads);
            jdkLoop(expected, transitive);
            ReadsClosure.close(reads, transitive);
            if (!expected.equals(reads)) {
                throw new AssertionError("round " + round + ": expected " + expected + " but got " + reads);
            }
        }
        System.out.println("OK: 300 module graphs identical");
    }

    private static Map<Object, Set<Object>> graph(Random random, int size, double density) {
        Map<Object, Set<Object>> graph = new HashMap<>();
        for (int from = 0; from < size; from++) {
            Set<Object> targets = new HashSet<>();
            for (int to = 0; to < size + 3; to++) {
                if (random.nextDouble() < density) {
                    targets.add("m" + to);
                }
            }
            graph.put("m" + from, targets);
        }
        return graph;
    }

    private static Map<Object, Set<Object>> copy(Map<Object, Set<Object>> graph) {
        Map<Object, Set<Object>> result = new HashMap<>();
        graph.forEach((key, value) -> result.put(key, new HashSet<>(value)));
        return result;
    }

    private static void jdkLoop(Map<Object, Set<Object>> g1, Map<Object, Set<Object>> g2) {
        boolean changed;
        List<Object> toAdd = new ArrayList<>();
        do {
            changed = false;
            for (Set<Object> m1Reads : g1.values()) {
                for (Object m2 : m1Reads) {
                    Set<Object> m2RequiresTransitive = g2.get(m2);
                    if (m2RequiresTransitive != null) {
                        for (Object m3 : m2RequiresTransitive) {
                            if (!m1Reads.contains(m3)) {
                                toAdd.add(m3);
                            }
                        }
                    }
                }
                if (!toAdd.isEmpty()) {
                    m1Reads.addAll(toAdd);
                    toAdd.clear();
                    changed = true;
                }
            }
        } while (changed);
    }
}
