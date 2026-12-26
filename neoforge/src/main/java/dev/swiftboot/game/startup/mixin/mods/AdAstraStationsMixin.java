package dev.swiftboot.game.startup.mixin.mods;

import dev.swiftboot.game.startup.StartupSteps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ad Astra downloads its radio station list synchronously, so a slow server delays the whole launch. */
@Pseudo
@Mixin(targets = "earth.terrarium.adastra.common.utils.radio.StationLoader", remap = false)
public abstract class AdAstraStationsMixin {
    @Shadow
    public static void init() {
        throw new AssertionError();
    }

    @Inject(method = "init", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$download(CallbackInfo callback) {
        if (StartupSteps.AD_ASTRA_STATIONS.runInBackground(() -> init())) {
            callback.cancel();
        }
    }

    @Inject(method = {"stations", "hasStation"}, at = @At("HEAD"))
    private static void swiftboot$awaitDownload(CallbackInfoReturnable<?> result) {
        StartupSteps.AD_ASTRA_STATIONS.await();
    }
}
