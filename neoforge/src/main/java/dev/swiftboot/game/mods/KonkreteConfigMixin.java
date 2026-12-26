package dev.swiftboot.game.mods;

import com.llamalad7.mixinextras.sugar.Local;
import dev.swiftboot.game.startup.WriteIfChanged;
import java.io.File;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FancyMenu and others rewrite their config plus a backup every launch, even if nothing changed. */
@Pseudo
@Mixin(targets = "de.keksuccino.konkrete.config.Config", remap = false)
abstract class KonkreteConfigMixin {
    @Shadow
    private File config;

    @Inject(
        method = "syncConfig",
        at = @At(value = "INVOKE", target = "Lde/keksuccino/konkrete/config/Config;backupConfig()Ljava/io/File;"),
        cancellable = true)
    private void swiftboot$writeIfChanged(CallbackInfo info, @Local(ordinal = 0) StringBuilder text) {
        if (WriteIfChanged.hasContent(config.toPath(), text)) {
            info.cancel();
        }
    }
}
