package dev.swiftboot.early;

import dev.swiftboot.agent.Log;
import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;

/**
 * ModLauncher parses every class so mods can transform it, but most come out unchanged. Skips those on the next
 * launch.
 */
final class UnchangedClasses {
    private static final String CLASSLOADING = "classloading";

    private final CachedList cache;
    private final Predicate<String> hasNoMixins;
    private final Set<String> unchanged;
    private final Collection<String> seen = new ConcurrentLinkedQueue<>();
    private volatile boolean recording;
    private volatile MethodHandle transformCheck;

    /** @param hasNoMixins true if no mixin targets the class; must be false until the mixins are known */
    UnchangedClasses(CachedList cache, Predicate<String> hasNoMixins) {
        this.cache = cache;
        this.hasNoMixins = hasNoMixins;
        this.unchanged = Set.copyOf(cache.read());
        this.recording = unchanged.isEmpty();
    }

    boolean contains(String name) {
        return unchanged.contains(name);
    }

    /** Replaces ModLauncher's transform(byte[] code, String name, String reason). Null = let it run. */
    byte[] skip(Object transformer, byte[] code, String name, String reason) throws Throwable {
        if (!CLASSLOADING.equals(reason) || code.length == 0 || !unchanged.contains(name) || !hasNoMixins.test(name)) {
            return null;
        }
        return (boolean) transformCheck(transformer).invoke(transformer, name.replace('.', '/')) ? null : code;
    }

    void transformed(byte[] code, String name, String reason, byte[] result) {
        if (recording && code == result && code.length > 0 && CLASSLOADING.equals(reason)) {
            seen.add(name);
        }
    }

    // (ClassTransformer, String) -> boolean, true if a transformer targets the class
    private MethodHandle transformCheck(Object transformer) throws ReflectiveOperationException {
        MethodHandle handle = transformCheck;
        if (handle == null) {
            Class<?> type = transformer.getClass();
            Class<?> store = Class.forName("cpw.mods.modlauncher.TransformStore", false, type.getClassLoader());
            MethodHandles.Lookup lookup = TrustedLookup.get();
            MethodHandle check = lookup.findVirtual(store, "needsTransforming", MethodType.methodType(boolean.class, String.class));
            handle = MethodHandles.filterArguments(check, 0, lookup.findGetter(type, "transformers", store))
                .asType(MethodType.methodType(boolean.class, Object.class, String.class));
            transformCheck = handle;
        }
        return handle;
    }

    void save() {
        if (recording) {
            recording = false;
            try {
                cache.write(List.copyOf(seen));
            } catch (IOException e) {
                Log.problem("Could not save the list of unchanged classes", e);
            }
            seen.clear();
        }
    }
}
