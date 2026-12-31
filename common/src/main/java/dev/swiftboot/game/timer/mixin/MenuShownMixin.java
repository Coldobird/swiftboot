package dev.swiftboot.game.timer.mixin;

import dev.swiftboot.game.GameLog;
import dev.swiftboot.game.timer.StartTimer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Overlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MenuShownMixin {
    @Inject(method = "setOverlay", at = @At("HEAD"))
    private void swiftboot$stopTimer(Overlay overlay, CallbackInfo info) {
        if (overlay == null) {
            StartTimer.stop();
            GameLog.menuShown();
        }
    }
}
