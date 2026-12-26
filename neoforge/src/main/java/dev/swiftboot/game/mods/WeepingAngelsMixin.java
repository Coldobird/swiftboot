package dev.swiftboot.game.mods;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Weeping Angels asks its server for the donators on the render thread, so the game freezes until it answers. */
@Pseudo
@Mixin(targets = "mc.craig.software.angels.donators.DonationChecker", remap = false)
abstract class WeepingAngelsMixin {
    @Shadow
    protected static HashSet<Object> modDonators;

    @Shadow
    public static ArrayList<Object> getRemoteDonators() {
        throw new AssertionError();
    }

    @Unique
    private static final long SWIFTBOOT$PAUSE = 5_000;
    @Unique
    private static long swiftboot$lastAsked = -SWIFTBOOT$PAUSE;

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$askInBackground(CallbackInfo info) {
        Minecraft game = Minecraft.getInstance();
        if (!game.isSameThread()) {
            return;
        }
        info.cancel();
        // the mod asks on every tick of a whole second, and only the wait kept it from sending 20 requests
        long now = Util.getMillis();
        if (now - swiftboot$lastAsked >= SWIFTBOOT$PAUSE) {
            swiftboot$lastAsked = now;
            CompletableFuture.supplyAsync(() -> getRemoteDonators(), Util.ioPool()).thenAcceptAsync(modDonators::addAll, game);
        }
    }
}
