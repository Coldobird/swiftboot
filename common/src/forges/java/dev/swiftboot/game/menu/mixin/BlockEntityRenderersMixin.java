package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.StepFrames;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityRenderers.class)
abstract class BlockEntityRenderersMixin {
    // after each finished renderer
    @Inject(method = "desc=/ImmutableMap\\$Builder;L/", at = @At(value = "INVOKE", remap = false, shift = At.Shift.AFTER,
        target = "Lcom/google/common/collect/ImmutableMap$Builder;put(Ljava/lang/Object;Ljava/lang/Object;)Lcom/google/common/collect/ImmutableMap$Builder;"))
    private static void swiftboot$drawMenu(CallbackInfo info) {
        StepFrames.drawIfDue();
    }
}
