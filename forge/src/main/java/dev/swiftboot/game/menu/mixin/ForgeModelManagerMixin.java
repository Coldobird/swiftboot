package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import dev.swiftboot.game.menu.EmptyModel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Like ModelManagerMixin, for the method that Forge adds. */
@Mixin(ModelManager.class)
abstract class ForgeModelManagerMixin {
    @Inject(method = "getModel(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/resources/model/BakedModel;", at = @At("RETURN"), cancellable = true, remap = false)
    private void swiftboot$emptyUntilLoaded(CallbackInfoReturnable<BakedModel> info) {
        if (info.getReturnValue() == null && EarlyMenu.isMenuRunning()) {
            info.setReturnValue(EmptyModel.get());
        }
    }
}
