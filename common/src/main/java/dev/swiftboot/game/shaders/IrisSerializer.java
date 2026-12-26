package dev.swiftboot.game.shaders;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Serializes an Iris object with all its fields, so equal strings mean equal objects. */
final class IrisSerializer {
    private static final String IRIS = "net.irisshaders.iris.";
    private static final int MAX_DEPTH = 6;

    private IrisSerializer() {
    }

    /** Throws on types we don't know how to serialize fully. */
    static String serialize(Object value) throws ReflectiveOperationException {
        return serialize(value, 0);
    }

    static String serializeSimpleFields(Object owner) throws ReflectiveOperationException {
        StringBuilder text = new StringBuilder();
        for (Field field : fields(owner.getClass())) {
            if (field.getType().isPrimitive() || field.getType().isEnum()) {
                text.append(quoted(field.getName())).append(serialize(field.get(owner)));
            }
        }
        return text.toString();
    }

    private static String serialize(Object value, int depth) throws ReflectiveOperationException {
        if (depth > MAX_DEPTH) {
            throw new ReflectiveOperationException("Too deep");
        }
        if (value == null) {
            return "null;";
        }
        if (value instanceof Enum<?> constant) {
            return quoted(constant.getDeclaringClass().getName()) + quoted(constant.name());
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return quoted(value.getClass().getName()) + quoted(value.toString());
        }
        if (value instanceof Map<?, ?> map) {
            return serialize(map, depth);
        }
        Class<?> type = value.getClass();
        if (!type.getName().startsWith(IRIS)) {
            throw new ReflectiveOperationException("Unknown content: " + type);
        }
        StringBuilder text = new StringBuilder(quoted(type.getName()));
        for (Field field : fields(type)) {
            text.append(quoted(field.getName())).append(serialize(field.get(value), depth + 1));
        }
        if (type.getSimpleName().equals("AlphaTest")) {
            // Iris special-cases one of two otherwise equal alpha tests, which only shows in the generated code
            text.append(quoted((String) type.getMethod("toExpression", String.class, String.class, String.class).invoke(value, "a", "b", "")));
        }
        return text.append(';').toString();
    }

    private static String serialize(Map<?, ?> map, int depth) throws ReflectiveOperationException {
        List<String> entries = new ArrayList<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            entries.add(serialize(entry.getKey(), depth + 1) + serialize(entry.getValue(), depth + 1));
        }
        entries.sort(null);
        return "map" + entries.size() + ":" + String.join("", entries);
    }

    private static List<Field> fields(Class<?> type) {
        List<Field> fields = new ArrayList<>();
        for (Class<?> part = type; part != null && part != Object.class; part = part.getSuperclass()) {
            for (Field field : part.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    fields.add(field);
                }
            }
        }
        return fields;
    }

    private static String quoted(String text) {
        return text.length() + ":" + text;
    }
}
