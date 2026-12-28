package dev.swiftboot.game.mods;

import dev.swiftboot.game.startup.CopiedFolder;
import java.net.URI;
import java.nio.file.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** TaCZ before 1.2.0 backs up, deletes and re-copies thousands of gun pack files every launch, changed or not. */
@Pseudo
@Mixin(targets = "com.tacz.guns.util.GetJarResources", remap = false)
abstract class TaczGunPackMixin {
    @Inject(method = "copyFolder(Ljava/net/URI;Ljava/nio/file/Path;)V", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$skipIfUnchanged(URI source, Path target, CallbackInfo copy) {
        if (new CopiedFolder(target).isUnchanged()) {
            copy.cancel();
        }
    }

    @Inject(method = "copyFolder(Ljava/net/URI;Ljava/nio/file/Path;)V", at = @At("RETURN"))
    private static void swiftboot$store(URI source, Path target, CallbackInfo copy) {
        new CopiedFolder(target).save(source);
    }
}
