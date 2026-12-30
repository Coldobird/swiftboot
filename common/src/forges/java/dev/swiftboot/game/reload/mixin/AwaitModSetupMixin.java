package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.ModSetup;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.ModelBakery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelBakery.class)
abstract class AwaitModSetupMixin {
    // the first call loads the missing model, before anything a mod can register is read
    @Inject(method = "loadBlockModel", at = @At("HEAD"))
    private void swiftboot$awaitModSetup(CallbackInfoReturnable<BlockModel> info) {
        ModSetup.await();
    }
}
