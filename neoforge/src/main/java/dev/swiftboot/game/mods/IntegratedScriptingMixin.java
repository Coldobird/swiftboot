package dev.swiftboot.game.mods;

import dev.swiftboot.game.startup.WriteIfChanged;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.CopyOption;
import java.nio.file.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Integrated Scripting extracts 70 MB of libraries every launch, and antivirus rescans them each time. */
@Pseudo
@Mixin(targets = "org.cyclops.integratedscripting.core.packageddependencies.PackagedDependenciesLoader", remap = false)
abstract class IntegratedScriptingMixin {
    @Redirect(method = "load", at = @At(value = "INVOKE",
        target = "Ljava/nio/file/Files;copy(Ljava/io/InputStream;Ljava/nio/file/Path;[Ljava/nio/file/CopyOption;)J"))
    private static long swiftboot$copyIfChanged(InputStream library, Path file, CopyOption[] replaceExisting) throws IOException {
        return WriteIfChanged.copy(library, file);
    }
}
