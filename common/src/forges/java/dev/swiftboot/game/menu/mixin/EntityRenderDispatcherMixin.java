package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    // some menus show the player
    @Inject(method = "getRenderer", at = @At("HEAD"))
    private void swiftboot$finishBeforeEntity(CallbackInfoReturnable<?> info) {
        EarlyMenu.finishWhileDrawing("an entity");
    }

    // added by the loader
    @Inject(method = "getSkinMap", at = @At("HEAD"), remap = false)
    private void swiftboot$finishBeforePlayer(CallbackInfoReturnable<?> info) {
        EarlyMenu.finishWhileDrawing("an entity");
    }
}
