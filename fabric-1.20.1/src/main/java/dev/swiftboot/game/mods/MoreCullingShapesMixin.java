package dev.swiftboot.game.mods;

import dev.swiftboot.game.models.ShapesWithoutModels;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * More Culling asks the model of a block state for a custom culling shape whenever Minecraft caches its shapes.
 * Valkyrien Skies does that for all states when a world opens, and with ModernFix's dynamic resources, which Swiftboot
 * turns on, every model would be loaded for it. So the shapes are first cached without the model, and again with it when
 * the culling shape is needed. Nothing else in the cache depends on the model.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class MoreCullingShapesMixin {
    @Unique
    private volatile boolean swiftboot$asksModel;
    // written after the cache, so that a thread that sees true also sees the new cache
    @Unique
    private volatile boolean swiftboot$hasModelShapes;

    @Shadow
    public abstract void initCache();

    @Inject(method = "initCache", at = @At("HEAD"))
    private void swiftboot$leaveOutModel(CallbackInfo info) {
        if (!swiftboot$asksModel) {
            ShapesWithoutModels.begin(this);
        }
    }

    @Inject(method = "initCache", at = @At("RETURN"))
    private void swiftboot$endBuildWithoutModel(CallbackInfo info) {
        ShapesWithoutModels.end();
    }

    @Inject(method = "getFaceOcclusionShape", at = @At("HEAD"))
    private void swiftboot$askModel(CallbackInfoReturnable<VoxelShape> result) {
        if (!swiftboot$hasModelShapes) {
            // FerriteCore's part of initCache isn't thread safe, and ModernFix builds the cache under this lock too
            synchronized (BlockBehaviour.BlockStateBase.class) {
                if (!swiftboot$asksModel) {
                    swiftboot$asksModel = true;
                    initCache();
                    swiftboot$hasModelShapes = true;
                }
            }
        }
    }
}
