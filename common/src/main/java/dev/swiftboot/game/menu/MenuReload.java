package dev.swiftboot.game.menu;

import java.util.concurrent.CompletableFuture;
import net.minecraft.server.packs.resources.ReloadInstance;

record MenuReload(ReloadInstance all, CompletableFuture<?> menu) implements ReloadInstance {
    @Override
    public CompletableFuture<?> done() {
        return menu;
    }

    @Override
    public float getActualProgress() {
        return all.getActualProgress();
    }
}
