package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.OverriddenModels;
import java.util.Map;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Cable Tiers loops over all models to find its own blocks. */
@Pseudo
@Mixin(targets = "com.ultramega.cabletiers.registry.ClientEventHandler", remap = false)
abstract class CableTiersModelsMixin {
    @Redirect(method = "onModelBake", at = @At(value = "INVOKE", target = "Ljava/util/Map;keySet()Ljava/util/Set;"))
    private Set<?> swiftboot$listOverridden(Map<?, ?> models) {
        return OverriddenModels.among(models);
    }
}
