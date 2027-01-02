package dev.swiftboot.game.mods;

import dev.swiftboot.game.models.ShapesWithoutModels;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives More Culling the missing model, which is always loaded. More Culling 0.19.0 crashes without a model.
 * See {@link MoreCullingShapesMixin}.
 */
@Mixin(BlockRenderDispatcher.class)
abstract class MoreCullingModelsMixin {
    @Shadow
    @Final
    private BlockModelShaper blockModelShaper;

    @Inject(method = "getBlockModel", at = @At("HEAD"), cancellable = true)
    private void swiftboot$missingModelForShapes(BlockState state, CallbackInfoReturnable<BakedModel> result) {
        if (ShapesWithoutModels.isBuilding(state)) {
            result.setReturnValue(blockModelShaper.getModelManager().getMissingModel());
        }
    }
}
