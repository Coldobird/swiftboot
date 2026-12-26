package dev.swiftboot.game;

import dev.swiftboot.game.mixin.ArrayVoxelShapeInvoker;
import dev.swiftboot.game.mixin.CubeVoxelShapeInvoker;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class MixinShapeFactory implements FastShapes.Factory {
    public static final MixinShapeFactory INSTANCE = new MixinShapeFactory();

    private MixinShapeFactory() {
    }

    @Override
    public VoxelShape cube(DiscreteVoxelShape cells) {
        return CubeVoxelShapeInvoker.swiftboot$create(cells);
    }

    @Override
    public VoxelShape array(DiscreteVoxelShape cells, DoubleArrayList xs, DoubleArrayList ys, DoubleArrayList zs) {
        return ArrayVoxelShapeInvoker.swiftboot$create(cells, xs, ys, zs);
    }
}
