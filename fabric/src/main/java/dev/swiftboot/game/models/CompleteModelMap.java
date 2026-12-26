package dev.swiftboot.game.models;

import java.lang.ref.SoftReference;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * ModernFix's model map creates values on get() but its key set is empty, so mods that iterate over it to replace
 * their models find nothing. This adds the keys back.
 */
public final class CompleteModelMap<K, V> extends AbstractMap<K, V> {
    @FunctionalInterface
    public interface Keys<K> {
        void forEach(Consumer<K> action);
    }

    private final Map<K, V> dynamic;
    private final Keys<K> keys;
    private final Set<K> added = new HashSet<>();
    private SoftReference<Set<K>> cachedKeys = new SoftReference<>(null);

    /** @param dynamic returns a value for any key and supports {@code put} */
    public CompleteModelMap(Map<K, V> dynamic, Keys<K> keys) {
        this.dynamic = dynamic;
        this.keys = keys;
    }

    @Override
    public V get(Object key) {
        return dynamic.get(key);
    }

    @Override
    public V getOrDefault(Object key, V other) {
        return containsKey(key) ? get(key) : other;
    }

    /** Always returns null. The old value would have to be loaded just to return it. */
    @Override
    public synchronized V put(K key, V value) {
        dynamic.put(key, value);
        Set<K> all = cachedKeys.get();
        if (added.add(key) && all != null && !all.contains(key)) {
            // don't clear the old set, someone may be iterating over it
            cachedKeys.clear();
        }
        return null;
    }

    @Override
    public boolean containsKey(Object key) {
        return all().contains(key);
    }

    @Override
    public int size() {
        return all().size();
    }

    @Override
    public Set<K> keySet() {
        return Collections.unmodifiableSet(all());
    }

    private synchronized Set<K> all() {
        Set<K> all = cachedKeys.get();
        if (all == null) {
            all = new HashSet<>(added);
            keys.forEach(all::add);
            cachedKeys = new SoftReference<>(all);
        }
        return all;
    }

    @Override
    public Set<Entry<K, V>> entrySet() {
        Set<K> all = all();
        return new AbstractSet<>() {
            @Override
            public Iterator<Entry<K, V>> iterator() {
                Iterator<K> iterator = all.iterator();
                return new Iterator<>() {
                    @Override
                    public boolean hasNext() {
                        return iterator.hasNext();
                    }

                    @Override
                    public Entry<K, V> next() {
                        return new LazyEntry(iterator.next());
                    }
                };
            }

            @Override
            public int size() {
                return all.size();
            }
        };
    }

    private final class LazyEntry implements Entry<K, V> {
        private final K key;

        LazyEntry(K key) {
            this.key = key;
        }

        @Override
        public K getKey() {
            return key;
        }

        @Override
        public V getValue() {
            return get(key);
        }

        @Override
        public V setValue(V value) {
            V old = get(key);
            put(key, value);
            return old;
        }
    }
}
