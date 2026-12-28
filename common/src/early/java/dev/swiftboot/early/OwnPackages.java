package dev.swiftboot.early;

import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;

/** The packages the game's class loader reads from its own modules right now, not from a parent loader. */
final class OwnPackages {
    private final Set<String> names;

    @SuppressWarnings("unchecked")
    OwnPackages(ClassLoader loader) throws ReflectiveOperationException {
        VarHandle packages = TrustedLookup.get().unreflectVarHandle(field(loader.getClass()));
        names = Set.copyOf(((Map<String, ?>) packages.get(loader)).keySet());
    }

    boolean contain(String className) {
        int end = className.lastIndexOf('.');
        return end > 0 && names.contains(className.substring(0, end));
    }

    // the game's loader is a subclass of ModuleClassLoader
    private static Field field(Class<?> type) throws NoSuchFieldException {
        for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
            if (owner.getName().equals("cpw.mods.cl.ModuleClassLoader")) {
                return owner.getDeclaredField("packageLookup");
            }
        }
        throw new NoSuchFieldException("packageLookup of " + type);
    }
}
