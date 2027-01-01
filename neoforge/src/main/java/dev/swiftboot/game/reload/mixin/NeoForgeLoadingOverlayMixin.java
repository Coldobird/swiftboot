package dev.swiftboot.game.reload.mixin;

import net.minecraft.Util;
import net.neoforged.neoforge.client.loading.NeoForgeLoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Skips the loading screen fade-out. */
@Mixin(NeoForgeLoadingOverlay.class)
abstract class NeoForgeLoadingOverlayMixin {
    @Unique
    private static final long SWIFTBOOT$ANIMATION_MILLIS = 2000L;

    @Redirect(method = "render", at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/Util;getMillis()J"))
    private long swiftboot$skipFadeOut() {
        // the clock starts with the window, and a time below zero would mean that loading isn't done
        return Math.max(0, Util.getMillis() - SWIFTBOOT$ANIMATION_MILLIS);
    }
}
