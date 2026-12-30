package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.ModSetup;
import java.util.concurrent.CompletableFuture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"net.minecraftforge.client.loading.ClientModLoader", "net.neoforged.neoforge.client.loading.ClientModLoader"}, remap = false)
abstract class ClientModLoaderMixin {
    @Inject(method = "onResourceReload", at = @At("HEAD"))
    private static void swiftboot$beginSetup(CallbackInfoReturnable<CompletableFuture<Void>> info) {
        ModSetup.begin();
    }

    @Inject(method = "startModLoading", at = @At("RETURN"))
    private static void swiftboot$finishSetup(CallbackInfo info) {
        ModSetup.finish();
    }
}
