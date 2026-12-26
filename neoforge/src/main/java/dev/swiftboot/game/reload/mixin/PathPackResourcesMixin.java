package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.JarListing;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PathPackResources.class)
abstract class PathPackResourcesMixin {
    @Inject(method = "listPath", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$listFromIndex(String namespace, Path root, List<String> folder, PackResources.ResourceOutput output, CallbackInfo info) {
        if (JarListing.list(namespace, root, folder, output)) {
            info.cancel();
        }
    }
}
