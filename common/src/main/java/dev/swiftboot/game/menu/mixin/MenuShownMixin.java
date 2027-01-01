package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.StartProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Overlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MenuShownMixin {
    @Inject(method = "setOverlay", at = @At("HEAD"))
    private void swiftboot$menuShown(Overlay overlay, CallbackInfo info) {
        if (overlay == null) {
            StartProgress.menuShown();
        }
    }

    @Inject(method = "abortResourcePackRecovery", at = @At("HEAD"))
    private void swiftboot$onFailure(CallbackInfo info) {
        StartProgress.failed();
    }
}
