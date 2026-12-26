package dev.swiftboot.game.startup.mixin.mods;

import ca.fxco.moreculling.api.blockstate.StateCullingShapeCache;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * More Culling computes the culling shape of every block state after each reload, which loads nearly every model. Do
 * it per state on first use instead. Priority is set so this runs after More Culling's own mixin.
 */
@Mixin(value = BlockBehaviour.BlockStateBase.class, priority = 1500)
abstract class MoreCullingShapesMixin {
    // bumped on each rebuild request, render thread only
    @Unique
    private volatile int swiftboot$requestedShapes;
    // request the current shapes belong to; written last so other threads never see half-built shapes
    @Unique
    private volatile int swiftboot$builtShapes;

    @Dynamic("Added by More Culling")
    @WrapMethod(method = "moreculling$initShapeCache", remap = false)
    private void swiftboot$deferBuild(Operation<Void> build) {
        if (Thread.holdsLock(this)) {
            build.call();
        } else {
            swiftboot$requestedShapes++;
        }
    }

    @Dynamic("Added by More Culling")
    @WrapMethod(method = "moreculling$getFaceCullingShape", remap = false)
    private VoxelShape swiftboot$buildIfNeeded(Direction face, Operation<VoxelShape> shape) {
        if (swiftboot$builtShapes != swiftboot$requestedShapes) {
            synchronized (this) {
                int request = swiftboot$requestedShapes;
                if (swiftboot$builtShapes != request) {
                    ((StateCullingShapeCache) this).moreculling$initShapeCache();
                    swiftboot$builtShapes = request;
                }
            }
        }
        return shape.call(face);
    }
}
