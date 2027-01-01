package dev.swiftboot.game.mods;

import com.mojang.blaze3d.platform.NativeImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * More Culling reads the texture of every new model. ModernFix's dynamic resources, which Swiftboot turns on, also make
 * models on the threads that generate the world, and a reload closes the old textures meanwhile. Minecraft doesn't check
 * that here, so the game crashed. Such a model is only needed until the reload is done.
 */
@Pseudo
@Mixin(targets = "ca.fxco.moreculling.utils.SpriteUtils", remap = false)
abstract class MoreCullingSpritesMixin {
    @Redirect(
        method = {"doesHaveTransparency*", "doesHaveTranslucency*"},
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;getLuminanceOrAlpha(II)B", remap = true))
    private static byte swiftboot$seeThroughIfClosed(NativeImage image, int x, int y) {
        return ((NativeImageAccessor) (Object) image).swiftboot$pixels() == 0 ? 0 : image.getLuminanceOrAlpha(x, y);
    }
}
