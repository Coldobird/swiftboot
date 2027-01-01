package dev.swiftboot.game.menu;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

/** Wraps a listener so it only waits for the previous one, not for every listener to finish preparing. */
public final class MenuListener implements PreparableReloadListener {
    private final PreparableReloadListener listener;
    private final CompletableFuture<?> previous;
    private final CompletableFuture<Void> finished = new CompletableFuture<>();

    public MenuListener(PreparableReloadListener listener, CompletableFuture<?> previous) {
        this.listener = listener;
        this.previous = previous;
    }

    /**
     * What the first listener waits for. Without Swiftboot, nothing is applied before the game has been created either, and
     * some mods only read their settings at the end of that.
     */
    public static CompletableFuture<?> gameCreated() {
        CompletableFuture<Void> created = new CompletableFuture<>();
        Minecraft.getInstance().tell(() -> created.complete(null));
        return created;
    }

    public PreparableReloadListener listener() {
        return listener;
    }

    public CompletableFuture<?> finished() {
        return finished;
    }

    @Override
    public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources, ProfilerFiller preparation, ProfilerFiller work,
        Executor workers, Executor game) {
        AtomicReference<CompletableFuture<?>> allPrepared = new AtomicReference<>(CompletableFuture.completedFuture(null));
        PreparationBarrier early = new PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T prepared) {
                allPrepared.set(barrier.wait(prepared));
                return previous.thenApply(done -> prepared);
            }
        };
        return listener.reload(early, resources, preparation, work, workers, game).whenComplete((done, error) -> {
            if (error == null) {
                finished.complete(null);
            } else {
                finished.completeExceptionally(error);
            }
        })
            // later listeners also rely on the ones before this
            .thenCompose(done -> allPrepared.get().thenApply(before -> null));
    }

    @Override
    public String getName() {
        return listener.getName();
    }
}
