package dev.swiftboot.game.reload;

import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class HorizontalShapesTest {
    private static final int ROUNDS = 300;
    private final Random random = new Random(7);

    public static void main(String[] args) {
        new HorizontalShapesTest().run();
    }

    private void run() {
        for (int round = 0; round < ROUNDS; round++) {
            List<VoxelShape> parts = IntStream.range(0, random.nextInt(9)).mapToObj(i -> randomBox()).toList();
            for (Direction direction : Direction.values()) {
                VoxelShape expected = turnStepByStep(joinStepByStep(parts.stream()), direction).optimize();
                VoxelShape actual = HorizontalShapes.rotateFromNorth(HorizontalShapes.union(parts.stream()), direction).optimize();
                requireSame(expected, actual, parts + " " + direction);
            }
        }
        System.out.println("HorizontalShapesTest: " + ROUNDS + " random shapes in 6 directions are equal");
    }

    private VoxelShape randomBox() {
        double[] x = randomRange();
        double[] y = randomRange();
        double[] z = randomRange();
        return Shapes.box(x[0], y[0], z[0], x[1], y[1], z[1]);
    }

    private double[] randomRange() {
        double cells = random.nextBoolean() ? 16.0 : 64.0;
        int from = random.nextInt((int) cells);
        int to = from + 1 + random.nextInt((int) cells - from);
        return new double[] {from / cells, to / cells};
    }

    private static VoxelShape joinStepByStep(Stream<VoxelShape> shapes) {
        return shapes.reduce((first, second) -> Shapes.joinUnoptimized(first, second, BooleanOp.OR)).orElse(Shapes.empty());
    }

    private static VoxelShape turnStepByStep(VoxelShape shape, Direction direction) {
        if (direction.getAxis() == Direction.Axis.Y || direction == Direction.NORTH) {
            return shape;
        }
        return joinStepByStep(Stream.concat(Stream.of(Shapes.empty()), shape.toAabbs().stream().map(box -> turn(box, direction))));
    }

    private static VoxelShape turn(AABB box, Direction direction) {
        return switch (direction) {
            case EAST -> Shapes.box(1.0 - box.maxZ, box.minY, box.minX, 1.0 - box.minZ, box.maxY, box.maxX);
            case SOUTH -> Shapes.box(1.0 - box.maxX, box.minY, 1.0 - box.maxZ, 1.0 - box.minX, box.maxY, 1.0 - box.minZ);
            default -> Shapes.box(box.minZ, box.minY, 1.0 - box.maxX, box.maxZ, box.maxY, 1.0 - box.minX);
        };
    }

    private static void requireSame(VoxelShape expected, VoxelShape actual, String input) {
        boolean sameBoxes = expected.toAabbs().equals(actual.toAabbs());
        boolean sameSpace = !Shapes.joinIsNotEmpty(expected, actual, BooleanOp.NOT_SAME);
        if (!sameBoxes || !sameSpace) {
            throw new AssertionError(input + "\nexpected " + expected.toAabbs() + "\nactual   " + actual.toAabbs());
        }
    }
}
