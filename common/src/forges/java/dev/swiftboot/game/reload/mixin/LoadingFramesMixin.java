package dev.swiftboot.game.reload.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Tasks from other threads each had to wait for the next loading screen frame. Run them between frames, and draw
 * fewer.
 */
@Mixin(Minecraft.class)
abstract class LoadingFramesMixin {
    @Unique
    private static final long SWIFTBOOT$NANOS_PER_FRAME = 50_000_000;
    @Shadow
    private Overlay overlay;
    @Unique
    private long swiftboot$lastFrame;

    @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;limitDisplayFPS(I)V"))
    private void swiftboot$runTasksUntilNextFrame(int limit) {
        if (!(overlay instanceof LoadingOverlay loading)) {
            RenderSystem.limitDisplayFPS(limit);
            return;
        }
        long next = swiftboot$lastFrame + SWIFTBOOT$NANOS_PER_FRAME;
        ((Minecraft) (Object) this).managedBlock(() -> System.nanoTime() - next >= 0 || overlay != loading);
        swiftboot$lastFrame = System.nanoTime();
    }
}
