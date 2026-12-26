package dev.swiftboot.game.timer.mixin;

import dev.swiftboot.game.timer.StartTimer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class MenuMixin {
    @Inject(method = "renderWithTooltip", at = @At("TAIL"))
    private void swiftboot$drawTimer(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo info) {
        StartTimer.drawMenu(graphics);
    }
}
