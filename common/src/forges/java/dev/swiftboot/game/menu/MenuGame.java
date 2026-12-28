package dev.swiftboot.game.menu;

import java.util.concurrent.CompletableFuture;

/** Parts of the game that aren't public. */
public interface MenuGame {
    /** Vanilla's fallback when resources fail to load: retry without the player's resource packs. */
    void swiftboot$resourcesFailed(Throwable error);

    /** Like a task from another thread: errors are logged and tasks it creates run after it. */
    void swiftboot$runTask(Runnable task);

    void swiftboot$runFrame();

    /** Vanilla handles a reload differently if another one is waiting, so that one is hidden meanwhile. */
    void swiftboot$withoutWaitingReload(Runnable work);

    /** True if a reload was requested during the current one. */
    boolean swiftboot$isReloadWaiting();

    /** Starts that reload. False if there is none. */
    boolean swiftboot$startWaitingReload();

    /** Cleans up after an error in the middle of a frame. */
    void swiftboot$dropFrame();

    /** A second request made while the first was hidden waits for the same reload. */
    static CompletableFuture<Void> restoreReload(CompletableFuture<Void> requested, CompletableFuture<Void> later) {
        if (later == null) {
            return requested;
        }
        if (requested != null) {
            later.whenComplete((done, error) -> {
                if (error == null) {
                    requested.complete(null);
                } else {
                    requested.completeExceptionally(error);
                }
            });
        }
        return later;
    }
}
