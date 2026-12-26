package dev.swiftboot.game.timer.mixin;

import dev.swiftboot.game.timer.StartTimer;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class LoadingScreenMixin {
    // after any loading screen, mods can replace it
    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/client/gui/screens/Overlay;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
    private void swiftboot$drawTimer(CallbackInfo info) {
        StartTimer.drawLoading();
    }
}
