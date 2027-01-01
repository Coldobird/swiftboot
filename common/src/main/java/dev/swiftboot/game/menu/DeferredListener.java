package dev.swiftboot.game.menu;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.UnaryOperator;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

/** Listener the menu doesn't need, runs behind the others. */
record DeferredListener(PreparableReloadListener listener, Runnable allPrepared, UnaryOperator<Executor> deferred, UnaryOperator<Executor> lowPriority)
    implements PreparableReloadListener {
    @Override
    public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources, ProfilerFiller preparation, ProfilerFiller work,
        Executor workers, Executor game) {
        PreparationBarrier reporting = new PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T prepared) {
                return barrier.wait(prepared).thenApply(done -> {
                    allPrepared.run();
                    return done;
                });
            }
        };
        return listener.reload(reporting, resources, preparation, work, lowPriority.apply(workers), deferred.apply(game));
    }

    @Override
    public String getName() {
        return listener.getName();
    }
}
