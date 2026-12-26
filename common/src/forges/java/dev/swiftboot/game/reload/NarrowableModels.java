package dev.swiftboot.game.reload;

import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;

/** Model registry that can hide models a mod would skip anyway. */
public interface NarrowableModels {
    /** Runs an action with only the models of matching blocks and items listed. */
    <T> T swiftboot$withOnly(Predicate<ResourceLocation> ids, Supplier<T> action);

    static <T> T withOnly(Map<?, ?> models, Predicate<ResourceLocation> ids, Supplier<T> action) {
        return models instanceof NarrowableModels narrowable ? narrowable.swiftboot$withOnly(ids, action) : action.get();
    }
}
