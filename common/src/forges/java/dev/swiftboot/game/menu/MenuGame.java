package dev.swiftboot.game.menu;

import java.util.concurrent.CompletableFuture;

/** Parts of the game that aren't public. */
public interface MenuGame {
    /** Vanilla's fallback when resources fail to load: retry without the player's resource packs. */
    void swiftboot$resourcesFailed(Throwable error);

    /** Like a task from another thread: errors are logged and tasks it creates run after it. */
    void swiftboot$runTask(Runnable task);

    void swiftboot$runFrame();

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

    /** Cleans up after an error in the middle of a frame. */
    void swiftboot$dropFrame();
}
