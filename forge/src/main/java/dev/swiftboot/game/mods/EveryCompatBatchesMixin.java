package dev.swiftboot.game.mods;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Every Compat splits its tasks into batches so big that one thread is still busy for seconds after the rest are done. */
@Pseudo
@Mixin(
    targets = {
        "net.mehvahdjukaar.every_compat.dynamicpack.ClientDynamicResourcesHandler",
        "net.mehvahdjukaar.every_compat.dynamicpack.ServerDynamicResourcesHandler"
    },
    remap = false)
abstract class EveryCompatBatchesMixin {
    @Unique
    private static final int SWIFTBOOT$BATCHES_PER_THREAD = 4;

    @Redirect(method = "regenerateDynamicAssets", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(II)I"))
    private int swiftboot$smallerBatches(int threads, int tasksPerThread) {
        return Math.max(1, tasksPerThread / SWIFTBOOT$BATCHES_PER_THREAD);
    }
}
