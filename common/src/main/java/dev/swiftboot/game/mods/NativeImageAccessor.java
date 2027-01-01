package dev.swiftboot.game.mods;

import com.mojang.blaze3d.platform.NativeImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NativeImage.class)
interface NativeImageAccessor {
    /** The address of the pixels, 0 after the image was closed. */
    @Accessor("pixels")
    long swiftboot$pixels();
}
