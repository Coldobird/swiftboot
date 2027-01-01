package dev.swiftboot.agent;

import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/**
 * System properties that leave our hooks out when they are listed. The Impossible Library crashes on values that aren't
 * strings.
 */
final class HookProperties extends Properties {
    private static final long serialVersionUID = 1;
    private final transient Map<Object, Object> hooks = new ConcurrentHashMap<>();

    private HookProperties(Properties original) {
        putAll(original);
        // defaults aren't entries
        for (String name : original.stringPropertyNames()) {
            setProperty(name, original.getProperty(name));
        }
    }

    static synchronized void install() {
        Properties current = System.getProperties();
        // another class loader can have its own copy of this class
        if (!current.getClass().getName().equals(HookProperties.class.getName())) {
            System.setProperties(new HookProperties(current));
        }
    }

    @Override
    public Object put(Object name, Object value) {
        return value instanceof String || !(name instanceof String text) || !text.startsWith("swiftboot.") ? super.put(name, value) : hooks.put(name, value);
    }

    @Override
    public Object get(Object name) {
        Object hook = hooks.get(name);
        return hook != null ? hook : super.get(name);
    }

    @Override
    public Object getOrDefault(Object name, Object other) {
        Object hook = hooks.get(name);
        return hook != null ? hook : super.getOrDefault(name, other);
    }

    @Override
    public boolean containsKey(Object name) {
        return hooks.containsKey(name) || super.containsKey(name);
    }

    @Override
    public Object remove(Object name) {
        Object hook = hooks.remove(name);
        return hook != null ? hook : super.remove(name);
    }
}
