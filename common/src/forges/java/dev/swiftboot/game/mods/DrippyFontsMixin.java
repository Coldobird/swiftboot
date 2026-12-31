package dev.swiftboot.game.mods;

import dev.swiftboot.game.GameLog;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.util.profiling.InactiveProfiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drippy Loading Screen blocks startup until all fonts are loaded. Its text can show up a moment later instead. */
@Mixin(value = LoadingOverlay.class, priority = 1500)
abstract class DrippyFontsMixin {
    @Inject(method = "loadFontsDrippy", at = @At("HEAD"), cancellable = true)
    private void swiftboot$loadFontsAsync(CallbackInfo info) {
        Minecraft game = Minecraft.getInstance();
        game.execute(() -> ((MinecraftFonts) game).swiftboot$fonts().reload(CompletableFuture::completedFuture, game.getResourceManager(),
            InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE, Util.backgroundExecutor(), game).exceptionally(error -> {
                GameLog.problem("Could not load the loading screen fonts", error);
                return null;
            }));
        info.cancel();
    }
}
