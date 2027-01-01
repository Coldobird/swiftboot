package dev.swiftboot.game.mods;

import java.util.concurrent.CompletableFuture;
import net.minecraft.util.Unit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Trimmed's models wait for a future that its maps complete. Once the maps are done, they replace it with a new one for
 * the next reload. Swiftboot lets them finish before the models ask for it, and then the models would wait forever for
 * the new one. Replace it at the start of the next reload instead.
 */
@Pseudo
@Mixin(targets = "dev.dhyces.trimmed.impl.client.maps.manager.ClientMapManager", remap = false)
abstract class TrimmedMapsMixin {
    @Shadow
    private static CompletableFuture<Unit> completable;

    @Inject(method = "reload", at = @At("HEAD"))
    private void swiftboot$renewFuture(CallbackInfoReturnable<CompletableFuture<Void>> info) {
        completable = new CompletableFuture<>();
    }

    @Inject(method = "finishReload", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$keepCompleted(CallbackInfo info) {
        info.cancel();
    }
}
