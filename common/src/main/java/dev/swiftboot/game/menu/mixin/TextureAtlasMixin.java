package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import dev.swiftboot.game.menu.LoadableAtlas;
import dev.swiftboot.game.menu.StepFrames;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin implements LoadableAtlas {
    @Unique
    private volatile boolean swiftboot$loaded;

    @Override
    public boolean swiftboot$isLoaded() {
        return swiftboot$loaded;
    }

    @Inject(method = "upload", at = @At("RETURN"))
    private void swiftboot$onUpload(CallbackInfo info) {
        swiftboot$loaded = true;
    }

    @Inject(method = "upload", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;uploadFirstFrame()V"))
    private void swiftboot$drawMenu(CallbackInfo info) {
        StepFrames.drawIfDue();
    }

    @Inject(method = "getSprite", at = @At("HEAD"))
    private void swiftboot$finishBeforeSprite(CallbackInfoReturnable<TextureAtlasSprite> info) {
        if (!swiftboot$loaded) {
            EarlyMenu.finishWhileDrawing("a texture");
        }
    }
}
