package dev.swiftboot.game.mods;

import dev.swiftboot.game.startup.WriteIfChanged;
import java.io.IOException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** BWG rewrites all its config files every launch. */
@Pseudo
@Mixin(targets = "net.potionstudios.biomeswevegone.config.ConfigLoader", remap = false)
abstract class BiomesWeveGoneConfigMixin {
    @Redirect(
        method = "loadConfig",
        at = @At(value = "INVOKE", target = "Ljava/nio/file/Files;writeString(Ljava/nio/file/Path;Ljava/lang/CharSequence;[Ljava/nio/file/OpenOption;)Ljava/nio/file/Path;"))
    private static Path swiftboot$writeIfChanged(Path file, CharSequence text, OpenOption[] none) throws IOException {
        return WriteIfChanged.writeString(file, text);
    }
}
