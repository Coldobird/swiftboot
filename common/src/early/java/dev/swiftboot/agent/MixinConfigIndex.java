package dev.swiftboot.agent;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Finds the mixin configs that target a class or own its package, so we don't ask several hundred configs each time. */
final class MixinConfigIndex {
    private static final String CONFIG_TYPE = "org.spongepowered.asm.mixin.extensibility.IMixinConfig";

    // index for a list of this size; configs don't change once they're in it
    private record Snapshot(List<?> configs, int size, Map<String, List<Integer>> byTarget, Map<String, List<Integer>> byPackage) {
        boolean describes(List<?> list) {
            return configs == list && size == list.size();
        }

        TreeSet<Integer> positions(String className) {
            TreeSet<Integer> positions = new TreeSet<>(byTarget.getOrDefault(className, List.of()));
            for (int dot = className.indexOf('.'); dot >= 0; dot = className.indexOf('.', dot + 1)) {
                positions.addAll(byPackage.getOrDefault(className.substring(0, dot + 1), List.of()));
            }
            return positions;
        }
    }

    private volatile Snapshot current;
    private volatile boolean unsupported;

    /** Configs where packageMatch or hasMixinsFor could be true, in the original order. */
    List<?> relevant(List<?> configs, String className) {
        Snapshot snapshot = snapshot(configs);
        if (snapshot == null) {
            return configs;
        }
        TreeSet<Integer> positions = snapshot.positions(className);
        List<Object> relevant = new ArrayList<>(positions.size());
        positions.forEach(position -> relevant.add(configs.get(position)));
        return relevant;
    }

    /** True if Mixin has selected its configs and none of them involves this class. */
    boolean isUnaffected(String className) {
        Snapshot known = current;
        Snapshot snapshot = known == null ? null : snapshot(known.configs);
        return snapshot != null && snapshot.positions(className).isEmpty();
    }

    private Snapshot snapshot(List<?> configs) {
        Snapshot snapshot = current;
        if (snapshot != null && snapshot.describes(configs) || unsupported) {
            return snapshot;
        }
        synchronized (this) {
            if (!unsupported && (current == null || !current.describes(configs))) {
                current = index(configs);
            }
            return current;
        }
    }

    // Mixin finishes a config, targets included, before adding it, so checking the list size is enough
    private Snapshot index(List<?> configs) {
        Map<String, List<Integer>> byTarget = new HashMap<>();
        Map<String, List<Integer>> byPackage = new HashMap<>();
        int size = configs.size();
        try {
            for (int i = 0; i < size; i++) {
                Object config = configs.get(i);
                Class<?> type = Class.forName(CONFIG_TYPE, false, config.getClass().getClassLoader());
                Method targets = type.getMethod("getTargets");
                Method mixinPackage = type.getMethod("getMixinPackage");
                for (Object target : (Collection<?>) targets.invoke(config)) {
                    byTarget.computeIfAbsent((String) target, key -> new ArrayList<>()).add(i);
                }
                // ends with a dot unless empty, and an empty package matches nothing
                byPackage.computeIfAbsent((String) mixinPackage.invoke(config), key -> new ArrayList<>()).add(i);
            }
            return new Snapshot(configs, size, byTarget, byPackage);
        } catch (ReflectiveOperationException error) {
            System.err.println("[Swiftboot] Could not index mixin configs: " + error);
            unsupported = true;
            return null;
        }
    }
}
