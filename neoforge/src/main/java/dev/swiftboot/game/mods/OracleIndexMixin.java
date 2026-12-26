package dev.swiftboot.game.mods;

import dev.swiftboot.game.menu.StartProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Oracle Index builds its search index with a neural network on all cores while the game is loading. */
@Pseudo
@Mixin(targets = "rearth.oracle.SemanticSearch", remap = false)
abstract class OracleIndexMixin {
    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;start()V"))
    private void swiftboot$startAfterLoading(Thread indexing) {
        StartProgress.runAfterMenu(indexing::start);
    }
}
