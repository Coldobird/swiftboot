package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.OverriddenModels;
import java.util.Map;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Refined Storage loops over all models to find its own blocks. */
@Pseudo
@Mixin(targets = "com.refinedmods.refinedstorage.setup.ClientSetup", remap = false)
abstract class RefinedStorageModelsMixin {
    @Redirect(method = "onModelBake", at = @At(value = "INVOKE", target = "Ljava/util/Map;keySet()Ljava/util/Set;"))
    private static Set<?> swiftboot$listOverridden(Map<?, ?> models) {
        return OverriddenModels.among(models);
    }
}
