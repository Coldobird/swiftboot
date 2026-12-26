package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import dev.swiftboot.game.menu.EmptyModel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelManager.class)
abstract class ModelManagerMixin {
    // buttons with an item on them crash the early menu without this
    @Inject(method = {"getMissingModel", "getModel(Lnet/minecraft/client/resources/model/ModelResourceLocation;)Lnet/minecraft/client/resources/model/BakedModel;"},
        at = @At("RETURN"), cancellable = true)
    private void swiftboot$emptyUntilLoaded(CallbackInfoReturnable<BakedModel> info) {
        if (info.getReturnValue() == null && EarlyMenu.isMenuRunning()) {
            info.setReturnValue(EmptyModel.get());
        }
    }
}
