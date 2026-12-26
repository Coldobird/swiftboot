package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import dev.swiftboot.game.menu.LoadableAtlas;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TextureManager.class)
abstract class TextureManagerMixin {
    // drawing with an empty texture sheet
    @Inject(method = "getTexture(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/texture/AbstractTexture;", at = @At("RETURN"))
    private void swiftboot$finishBeforeAtlas(ResourceLocation id, CallbackInfoReturnable<AbstractTexture> info) {
        if (EarlyMenu.isLoading() && info.getReturnValue() instanceof LoadableAtlas atlas && !atlas.swiftboot$isLoaded()) {
            EarlyMenu.finishWhileDrawing(id.toString());
        }
    }
}
