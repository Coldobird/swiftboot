package dev.swiftboot.game.reload.mixin;

import java.util.Collection;
import java.util.function.Consumer;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SpriteLoader.class)
abstract class SpriteLoaderMixin {
    // Each sprite's mipmaps are independent, but vanilla generates a whole atlas on one thread.
    @Redirect(method = "lambda$stitch$2", at = @At(value = "INVOKE", target = "Ljava/util/Collection;forEach(Ljava/util/function/Consumer;)V"))
    private static void swiftboot$generateMipmapsInParallel(Collection<TextureAtlasSprite> sprites, Consumer<TextureAtlasSprite> shrink) {
        sprites.parallelStream().forEach(shrink);
    }
}
