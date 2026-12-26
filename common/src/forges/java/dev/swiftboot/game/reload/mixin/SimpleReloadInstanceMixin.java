package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.LowPriorityWorkers;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.util.Unit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SimpleReloadInstance.class)
abstract class SimpleReloadInstanceMixin {
    @Inject(method = "of", at = @At("HEAD"))
    private static void swiftboot$startWorkers(ResourceManager resources, List<PreparableReloadListener> listeners, Executor workers, Executor game,
                                           CompletableFuture<Unit> start, CallbackInfoReturnable<?> created) {
        LowPriorityWorkers.begin(listeners);
    }

    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static List<PreparableReloadListener> swiftboot$finishEarly(List<PreparableReloadListener> listeners) {
        return LowPriorityWorkers.finishEarly(listeners);
    }

    // vanilla passes the same executor to every listener, so replace it here (m_10827_ is the SRG name on Forge
    // 1.20.1)
    @ModifyVariable(method = {"lambda$of$0", "m_10827_"}, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static Executor swiftboot$chooseWorkers(
        Executor workers, Executor sameWorkers, PreparableReloadListener.PreparationBarrier barrier, ResourceManager resources, PreparableReloadListener listener) {
        return LowPriorityWorkers.workersFor(listener, workers);
    }
}
