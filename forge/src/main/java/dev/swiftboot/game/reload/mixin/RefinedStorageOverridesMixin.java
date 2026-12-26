package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.OverriddenModels;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.refinedmods.refinedstorage.render.BakedModelOverrideRegistry", remap = false)
abstract class RefinedStorageOverridesMixin {
    @Inject(method = "add", at = @At("HEAD"))
    private void swiftboot$store(ResourceLocation id, @Coerce Object factory, CallbackInfo info) {
        OverriddenModels.add(id);
    }
}
