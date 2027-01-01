package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game loads datapacks before this screen opens. The ones from the mod Indestructible need Epic Fight's entity renderers. */
@Mixin(CreateWorldScreen.class)
abstract class CreateWorldScreenMixin {
    @Inject(method = "openFresh", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$finishBeforeDatapacks(Minecraft minecraft, Screen previous, CallbackInfo info) {
        if (!EarlyMenu.finishForNewWorld(() -> CreateWorldScreen.openFresh(minecraft, previous))) {
            info.cancel();
        }
    }
}
