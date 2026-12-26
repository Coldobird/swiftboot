package dev.swiftboot.game.startup.mixin.mods;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.razz.decocraft.Decocraft", remap = false)
public abstract class DecocraftMixin {
    // loading the class starts the prefetch, see DecocraftBlocksMixin
    @Inject(method = "<init>", at = @At("TAIL"))
    private void swiftboot$readModelsEarly(CallbackInfo callback) {
        try {
            Class.forName("com.razz.decocraft.common.ModuleBlocks", true, getClass().getClassLoader());
        } catch (ClassNotFoundException e) {
            // Decocraft then loads its models itself
        }
    }
}
