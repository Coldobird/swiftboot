package dev.swiftboot.fabric.loading;

import dev.swiftboot.agent.Log;
import java.lang.reflect.Field;
import java.net.URLClassLoader;
import java.util.Optional;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/** What Fabric's class loader keeps private. */
public final class KnotLoader {
    private final Object loaderDelegate;
    private final Field transformer;

    KnotLoader(ClassLoader loader) throws ReflectiveOperationException {
        loaderDelegate = PrivateFields.read(loader, "delegate");
        transformer = PrivateFields.find(loaderDelegate.getClass(), "mixinTransformer");
    }

    /** Gets every class of the game and the mods. */
    IMixinTransformer transformer() throws IllegalAccessException {
        return (IMixinTransformer) transformer.get(loaderDelegate);
    }

    void setTransformer(IMixinTransformer replacement) throws IllegalAccessException {
        transformer.set(loaderDelegate, replacement);
    }

    /** The part of Fabric's class loader with the jars of the game and all mods. */
    public static Optional<URLClassLoader> classPath(ClassLoader loader) {
        try {
            return Optional.of((URLClassLoader) PrivateFields.read(loader, "urlLoader"));
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.problem("Could not find Fabric's class path", e);
            return Optional.empty();
        }
    }
}
