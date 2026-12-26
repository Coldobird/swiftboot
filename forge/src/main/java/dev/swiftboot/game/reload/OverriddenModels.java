package dev.swiftboot.game.reload;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

/** Blocks and items whose models are replaced by Refined Storage or its addons. */
public final class OverriddenModels {
    private static final Set<ResourceLocation> IDS = ConcurrentHashMap.newKeySet();

    private OverriddenModels() {
    }

    public static void add(ResourceLocation id) {
        IDS.add(id);
    }

    /** Locations of those models, or all models if we don't know any. */
    public static Set<?> among(Map<?, ?> models) {
        return IDS.isEmpty() ? models.keySet() : NarrowableModels.<Set<?>>withOnly(models, OverriddenModels::isOverridden, models::keySet);
    }

    private static boolean isOverridden(ResourceLocation model) {
        // a model location never equals the plain block or item id
        return IDS.contains(new ResourceLocation(model.getNamespace(), model.getPath()));
    }
}
