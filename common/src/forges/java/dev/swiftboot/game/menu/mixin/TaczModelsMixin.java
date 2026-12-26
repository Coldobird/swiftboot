package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.StepFrames;
import java.util.concurrent.CompletableFuture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** TaCZ builds gun models on its own thread and waits for seconds, long enough to keep drawing the menu. */
@Pseudo
@Mixin(targets = "com.tacz.guns.client.resource.ClientIndexManager", remap = false)
abstract class TaczModelsMixin {
    @Redirect(method = "preloadExternalModels", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;join()Ljava/lang/Object;"))
    private static Object swiftboot$drawWhileWaiting(CompletableFuture<?> models) {
        StepFrames.waitFor(models);
        return models.join();
    }
}
