package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
    // vanilla only ignores the mouse behind a loading screen, a key could open the same world twice
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void swiftboot$ignoreKeysWhileWaiting(CallbackInfo info) {
        if (EarlyMenu.isWaiting()) {
            info.cancel();
        } else {
            EarlyMenu.playerActed();
        }
    }
}
