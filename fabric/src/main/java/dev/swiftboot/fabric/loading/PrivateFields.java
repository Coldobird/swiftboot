package dev.swiftboot.fabric.loading;

import java.lang.reflect.Field;

/** For what Fabric, Mixin and LibJF keep to themselves. */
final class PrivateFields {
    private PrivateFields() {
    }

    static Object read(Object owner, String name) throws ReflectiveOperationException {
        return find(owner.getClass(), name).get(owner);
    }

    static Field find(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
