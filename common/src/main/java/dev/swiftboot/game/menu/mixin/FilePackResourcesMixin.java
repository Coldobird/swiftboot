package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import net.minecraft.server.packs.FilePackResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Radical Cobblemon Trainers closes resource packs after reading them, while other mods can still be reading. */
@Mixin(FilePackResources.class)
abstract class FilePackResourcesMixin {
    @Inject(method = "close", at = @At("HEAD"), cancellable = true)
    private void swiftboot$closeAfterLoading(CallbackInfo info) {
        if (EarlyMenu.postponeClose((FilePackResources) (Object) this)) {
            info.cancel();
        }
    }
}
