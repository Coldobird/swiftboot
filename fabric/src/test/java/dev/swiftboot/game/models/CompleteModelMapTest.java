package dev.swiftboot.game.models;

import static dev.swiftboot.TestUtil.check;

import java.util.AbstractMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CompleteModelMapTest {
    // same behavior as ModernFix's map: get() works for any key, iteration is empty
    private static final class Dynamic extends AbstractMap<String, String> {
        private final Map<String, String> put = new HashMap<>();
        private int created;

        @Override
        public String get(Object key) {
            String value = put.get(key);
            if (value != null) {
                return value;
            }
            created++;
            return "model of " + key;
        }

        @Override
        public String put(String key, String value) {
            return put.put(key, value);
        }

        @Override
        public Set<Entry<String, String>> entrySet() {
            return Set.of();
        }
    }

    public static void main(String[] args) {
        Dynamic dynamic = new Dynamic();
        Map<String, String> models = new CompleteModelMap<>(dynamic, action -> List.of("a", "b", "c").forEach(action));
        check(models.keySet().equals(Set.of("a", "b", "c")) && models.size() == 3 && !models.isEmpty(), "keys");
        check(models.containsKey("a") && !models.containsKey("x"), "containsKey");
        check(dynamic.created == 0, "created models only to list them");
        check(models.get("a").equals("model of a") && models.getOrDefault("x", "none").equals("none"), "get");
        for (String key : models.keySet()) {
            models.put(key, "changed " + key);
            models.put("new " + key, "added");
        }
        check(models.get("b").equals("changed b") && models.containsKey("new b") && models.size() == 6, "put while looping");
        models.replaceAll((key, value) -> value + "!");
        Map<String, String> expected = new HashMap<>();
        for (String key : List.of("a", "b", "c")) {
            expected.put(key, "changed " + key + "!");
            expected.put("new " + key, "added!");
        }
        check(models.equals(expected) && new HashSet<>(models.values()).equals(new HashSet<>(expected.values())), "replaceAll " + models);
        System.out.println("OK: lists, changes and adds models like a full map");
    }
}
