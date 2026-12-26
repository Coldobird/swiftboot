package dev.swiftboot.game.reload;

import java.util.Arrays;
import java.util.stream.Stream;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Joins and rotates shapes with a single union instead of one per box. */
public final class HorizontalShapes {
    private HorizontalShapes() {
    }

    public static VoxelShape union(Stream<VoxelShape> shapes) {
        VoxelShape[] all = shapes.toArray(VoxelShape[]::new);
        return all.length == 0 ? Shapes.empty() : Shapes.or(all[0], Arrays.copyOfRange(all, 1, all.length));
    }

    public static VoxelShape rotateFromNorth(VoxelShape shape, Direction direction) {
        return switch (direction) {
            case EAST -> union(shape.toAabbs().stream().map(HorizontalShapes::toEast));
            case SOUTH -> union(shape.toAabbs().stream().map(HorizontalShapes::toSouth));
            case WEST -> union(shape.toAabbs().stream().map(HorizontalShapes::toWest));
            default -> shape;
        };
    }

    private static VoxelShape toEast(AABB box) {
        return Shapes.box(1.0 - box.maxZ, box.minY, box.minX, 1.0 - box.minZ, box.maxY, box.maxX);
    }

    private static VoxelShape toSouth(AABB box) {
        return Shapes.box(1.0 - box.maxX, box.minY, 1.0 - box.maxZ, 1.0 - box.minX, box.maxY, 1.0 - box.minZ);
    }

    private static VoxelShape toWest(AABB box) {
        return Shapes.box(box.minZ, box.minY, 1.0 - box.maxX, box.maxZ, box.maxY, 1.0 - box.minX);
    }
}
