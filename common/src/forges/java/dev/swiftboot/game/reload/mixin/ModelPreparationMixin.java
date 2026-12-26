package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.LowPriorityWorkers;
import net.minecraft.client.resources.model.ModelManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelManager.class)
abstract class ModelPreparationMixin {
    @Inject(method = "loadModels", at = @At("HEAD"))
    private void swiftboot$raiseWorkerPriority(CallbackInfoReturnable<?> models) {
        LowPriorityWorkers.raisePriority();
    }
}
