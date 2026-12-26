package dev.swiftboot.game.startup.mixin;

import com.mojang.blaze3d.audio.Library;
import dev.swiftboot.game.startup.SoundDevicePrefetch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Library.class)
public abstract class LibraryMixin {
    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/audio/Library;getDefaultDeviceName()Ljava/lang/String;"))
    private String swiftboot$usePrefetchedDeviceName() {
        return SoundDevicePrefetch.defaultDeviceName();
    }
}
