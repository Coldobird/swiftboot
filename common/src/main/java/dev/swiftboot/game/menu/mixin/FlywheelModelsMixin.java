package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.StepFrames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Flywheel asks for all of Create's models in a row, and with ModernFix each one is only made then. */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.lib.model.baked.PartialModelEventHandler", remap = false)
abstract class FlywheelModelsMixin {
    // between two models
    @Inject(method = "onBakingCompleted", at = @At(value = "INVOKE", target = "Ldev/engine_room/flywheel/lib/model/baked/PartialModel;modelLocation()Lnet/minecraft/resources/ResourceLocation;"))
    private static void swiftboot$drawMenu(CallbackInfo info) {
        StepFrames.drawIfDue();
    }
}
