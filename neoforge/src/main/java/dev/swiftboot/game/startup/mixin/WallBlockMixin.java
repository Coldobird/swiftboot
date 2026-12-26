package dev.swiftboot.game.startup.mixin;

import dev.swiftboot.game.startup.WallShapes;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies before ModernFix's wall patch, which fails on walls with extra properties. */
@Mixin(value = WallBlock.class, priority = 900)
public abstract class WallBlockMixin extends Block {
    private WallBlockMixin(Properties properties) {
        super(properties);
    }

    @Inject(method = "makeShapes", at = @At("HEAD"), cancellable = true)
    private void swiftboot$reuseShapes(float a, float b, float c, float d, float e, float f, CallbackInfoReturnable<Map<BlockState, VoxelShape>> result) {
        Map<BlockState, VoxelShape> shapes = WallShapes.get(new WallShapes.Dimensions(a, b, c, d, e, f), defaultBlockState());
        if (shapes != null) {
            result.setReturnValue(shapes);
        }
    }

    @Inject(method = "makeShapes", at = @At("RETURN"))
    private void swiftboot$cacheShapes(float a, float b, float c, float d, float e, float f, CallbackInfoReturnable<Map<BlockState, VoxelShape>> result) {
        WallShapes.add(new WallShapes.Dimensions(a, b, c, d, e, f), defaultBlockState(), result.getReturnValue());
    }
}
