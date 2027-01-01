package dev.swiftboot.game.mods;

import dev.swiftboot.game.menu.EarlyMenu;
import dev.swiftboot.game.menu.StartProgress;
import java.util.concurrent.CompletableFuture;
import net.minecraft.util.Unit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Trimmed's models wait for a future that its maps complete. Once the maps are done, they replace it with a new one for
 * the next reload. Swiftboot lets them finish before the models ask for it, and then the models would wait forever for
 * the new one. Replace it once everything is loaded instead.
 */
@Pseudo
@Mixin(targets = "dev.dhyces.trimmed.impl.client.maps.manager.ClientMapManager", remap = false)
abstract class TrimmedMapsMixin {
    @Shadow
    private static CompletableFuture<Unit> completable;

    @Inject(method = "finishReload", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$keepCompleted(CallbackInfo info) {
        info.cancel();
        StartProgress.runAfterMenu(() -> {
            if (!EarlyMenu.postpone(TrimmedMapsMixin::swiftboot$renewFuture)) {
                swiftboot$renewFuture();
            }
        });
    }

    @Unique
    private static void swiftboot$renewFuture() {
        completable = new CompletableFuture<>();
    }
}
