package dev.swiftboot.game.mixin;

import dev.swiftboot.game.FastJoin;
import java.util.BitSet;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.IndexMerger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BitSetDiscreteVoxelShape.class)
abstract class BitSetDiscreteVoxelShapeMixin {
    @Shadow
    @Final
    private BitSet storage;
    @Shadow
    private int xMin;
    @Shadow
    private int yMin;
    @Shadow
    private int zMin;
    @Shadow
    private int xMax;
    @Shadow
    private int yMax;
    @Shadow
    private int zMax;

    @Inject(method = "join", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$joinWithLoops(
        DiscreteVoxelShape first, DiscreteVoxelShape second, IndexMerger xs, IndexMerger ys, IndexMerger zs, BooleanOp op,
        CallbackInfoReturnable<BitSetDiscreteVoxelShape> result) {
        BitSetDiscreteVoxelShape joined = new BitSetDiscreteVoxelShape(xs.size() - 1, ys.size() - 1, zs.size() - 1);
        BitSetDiscreteVoxelShapeMixin cells = (BitSetDiscreteVoxelShapeMixin) (Object) joined;
        int[] bounds = FastJoin.join(swiftboot$cells(first), swiftboot$cells(second), swiftboot$steps(xs), swiftboot$steps(ys),
            swiftboot$steps(zs), op, cells.storage, joined.getYSize(), joined.getZSize());
        cells.xMin = bounds[0];
        cells.yMin = bounds[1];
        cells.zMin = bounds[2];
        cells.xMax = bounds[3] + 1;
        cells.yMax = bounds[4] + 1;
        cells.zMax = bounds[5] + 1;
        result.setReturnValue(joined);
    }

    @Unique
    private static FastJoin.Cells swiftboot$cells(DiscreteVoxelShape shape) {
        BitSet bits = shape.getClass() == BitSetDiscreteVoxelShape.class ? ((BitSetDiscreteVoxelShapeMixin) (Object) shape).storage : null;
        return new FastJoin.Cells(shape, bits);
    }

    @Unique
    private static FastJoin.Steps swiftboot$steps(IndexMerger merger) {
        FastJoin.Steps steps = new FastJoin.Steps(Math.max(merger.size() - 1, 0));
        merger.forMergedIndexes(steps::add);
        return steps;
    }
}
