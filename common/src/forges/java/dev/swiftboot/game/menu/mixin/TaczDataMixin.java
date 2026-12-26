package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.StepFrames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** TaCZ reads all of its gun models in one step. */
@Pseudo
@Mixin(targets = "com.tacz.guns.resource.manager.LazyJsonDataManager", remap = false)
abstract class TaczDataMixin {
    // before each file
    @Inject(method = "loadResourceFromElement", at = @At("HEAD"))
    private void swiftboot$drawMenu(CallbackInfoReturnable<?> info) {
        StepFrames.drawIfDue();
    }
}
