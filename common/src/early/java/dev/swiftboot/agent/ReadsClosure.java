package dev.swiftboot.agent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Same result as the propagation loop in java.lang.module.Resolver: a module reads everything its dependencies
 * "require transitively". The JDK does it with hash sets in cubic time, bit sets take almost none.
 */
final class ReadsClosure {
    private ReadsClosure() {
    }

    static void close(Map<Object, Set<Object>> reads, Map<Object, Set<Object>> transitive) {
        Map<Object, Integer> ids = new HashMap<>();
        List<Object> modules = new ArrayList<>();
        index(reads, ids, modules);
        index(transitive, ids, modules);
        int words = (modules.size() + 63) >> 6;
        long[][] exported = new long[modules.size()][];
        transitive.forEach((module, targets) -> exported[ids.get(module)] = toBits(targets, ids, words));

        List<Set<Object>> sets = new ArrayList<>(reads.values());
        List<long[]> original = new ArrayList<>();
        List<long[]> rows = new ArrayList<>();
        for (Set<Object> set : sets) {
            long[] row = toBits(set, ids, words);
            original.add(row);
            rows.add(row.clone());
        }
        for (long[] row : rows) {
            while (expand(row, exported)) {
                // the new ones can have transitive requires too
            }
        }
        for (int i = 0; i < sets.size(); i++) {
            for (int word = 0; word < words; word++) {
                long added = rows.get(i)[word] & ~original.get(i)[word];
                for (; added != 0; added &= added - 1) {
                    sets.get(i).add(modules.get((word << 6) + Long.numberOfTrailingZeros(added)));
                }
            }
        }
    }

    private static boolean expand(long[] row, long[][] exported) {
        boolean changed = false;
        for (int word = 0; word < row.length; word++) {
            for (long bits = row[word]; bits != 0; bits &= bits - 1) {
                long[] targets = exported[(word << 6) + Long.numberOfTrailingZeros(bits)];
                if (targets == null) {
                    continue;
                }
                for (int i = 0; i < row.length; i++) {
                    long merged = row[i] | targets[i];
                    changed |= merged != row[i];
                    row[i] = merged;
                }
            }
        }
        return changed;
    }

    private static void index(Map<Object, Set<Object>> graph, Map<Object, Integer> ids, List<Object> modules) {
        graph.forEach((module, targets) -> {
            add(module, ids, modules);
            targets.forEach(target -> add(target, ids, modules));
        });
    }

    private static void add(Object module, Map<Object, Integer> ids, List<Object> modules) {
        if (ids.putIfAbsent(module, modules.size()) == null) {
            modules.add(module);
        }
    }

    private static long[] toBits(Set<Object> targets, Map<Object, Integer> ids, int words) {
        long[] bits = new long[words];
        for (Object target : targets) {
            int id = ids.get(target);
            bits[id >> 6] |= 1L << id;
        }
        return bits;
    }
}
