package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FancyMenu shows no custom layouts, such as the pack's own menu, until the first reload has ended. */
@Pseudo
@Mixin(targets = "de.keksuccino.fancymenu.customization.layer.ScreenCustomizationLayerHandler", remap = false)
abstract class FancyMenuLayoutsMixin {
    @Inject(method = "isBeforeFinishInitialMinecraftReload", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$customizeEarlyMenu(CallbackInfoReturnable<Boolean> info) {
        if (EarlyMenu.isMenuOpen()) {
            info.setReturnValue(false);
        }
    }
}
