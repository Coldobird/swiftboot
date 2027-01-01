package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The loader adds this method, for mods that draw a player. */
@Mixin(EntityRenderDispatcher.class)
abstract class SkinMapMixin {
    @Inject(method = "getSkinMap", at = @At("HEAD"), remap = false)
    private void swiftboot$finishBeforePlayer(CallbackInfoReturnable<?> info) {
        EarlyMenu.finishWhileDrawing("an entity");
    }
}
