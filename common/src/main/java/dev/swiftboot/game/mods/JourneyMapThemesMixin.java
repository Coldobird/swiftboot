package dev.swiftboot.game.mods;

import dev.swiftboot.game.startup.UnpackedFiles;
import java.io.File;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** JourneyMap extracts all its theme images every launch. */
@Pseudo
@Mixin(targets = "journeymap.client.io.FileHandler", remap = false)
abstract class JourneyMapThemesMixin {
    @Inject(method = "copyFromZip", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$skipIfUnpacked(String jar, String prefix, File folder, boolean overwrite, CallbackInfoReturnable<Boolean> copied) {
        if (overwrite && new UnpackedFiles(new File(jar), prefix, folder).areComplete()) {
            copied.setReturnValue(true);
        }
    }
}
