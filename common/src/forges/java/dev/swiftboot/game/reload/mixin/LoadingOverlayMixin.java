package dev.swiftboot.game.reload.mixin;

import net.minecraft.Util;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Mods like Drippy Loading Screen bring back the vanilla loading screen, which takes two seconds to fade out. */
@Mixin(LoadingOverlay.class)
abstract class LoadingOverlayMixin {
    @Unique
    private static final long SWIFTBOOT$ANIMATION_MILLIS = 2000L;
    @Shadow
    @Final
    private boolean fadeIn;
    @Shadow
    private long fadeOutStart;

    // Drippy also sets the animation start, so change the current time instead
    @Redirect(method = "render", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/Util;getMillis()J"))
    private long swiftboot$skipAnimation() {
        long now = Util.getMillis();
        // fadeIn is only set for reloads during the game, those keep the animation
        return fadeIn || fadeOutStart < 0 ? now : Math.max(now, fadeOutStart + SWIFTBOOT$ANIMATION_MILLIS);
    }
}
