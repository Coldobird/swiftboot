package dev.swiftboot.game.startup.mixin;

import com.mojang.datafixers.DSL.TypeReference;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.main.Main;
import net.minecraft.util.datafix.DataFixers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Moves building the data fixers to the background while blocks and items register. */
@Mixin(Main.class)
abstract class MainMixin {
    @Redirect(method = "main", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/datafix/DataFixers;optimize(Ljava/util/Set;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<?> swiftboot$optimizeDataFixersAsync(Set<TypeReference> types) {
        CompletableFuture<CompletableFuture<?>> started = CompletableFuture.supplyAsync(() -> DataFixers.optimize(types), task -> {
            Thread thread = new Thread(task, "Swiftboot data fixers");
            thread.setDaemon(true);
            thread.start();
        });
        return started.thenCompose(optimizing -> optimizing);
    }
}
