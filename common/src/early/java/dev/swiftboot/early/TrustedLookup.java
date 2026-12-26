package dev.swiftboot.early;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import sun.misc.Unsafe;

/** Access to private members of the JDK and the mod loader, whose modules aren't open to us. */
final class TrustedLookup {
    private static final Unsafe UNSAFE = findUnsafe();
    private static final MethodHandles.Lookup LOOKUP = lookup();

    private TrustedLookup() {
    }

    static MethodHandles.Lookup get() {
        return LOOKUP;
    }

    static Unsafe unsafe() {
        return UNSAFE;
    }

    /** Works on final instance fields too. */
    @SuppressWarnings({"removal", "deprecation"})
    static void replace(Object owner, Field field, Object value) {
        UNSAFE.putObjectVolatile(owner, UNSAFE.objectFieldOffset(field), value);
    }

    private static Unsafe findUnsafe() {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    @SuppressWarnings({"removal", "deprecation"})
    private static MethodHandles.Lookup lookup() {
        try {
            Field field = MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
            return (MethodHandles.Lookup) UNSAFE.getObject(UNSAFE.staticFieldBase(field), UNSAFE.staticFieldOffset(field));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
}
