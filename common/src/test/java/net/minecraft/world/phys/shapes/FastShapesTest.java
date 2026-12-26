package net.minecraft.world.phys.shapes;

import static dev.swiftboot.TestUtil.check;

import dev.swiftboot.game.FastShapes;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import java.util.Random;

/** Compares FastShapes with vanilla. In this package to access vanilla's constructors. */
public final class FastShapesTest {
    private static final FastShapes.Factory FACTORY = new FastShapes.Factory() {
        @Override
        public VoxelShape cube(DiscreteVoxelShape cells) {
            return new CubeVoxelShape(cells);
        }

        @Override
        public VoxelShape array(DiscreteVoxelShape cells, DoubleArrayList xs, DoubleArrayList ys, DoubleArrayList zs) {
            return new ArrayVoxelShape(cells, xs, ys, zs);
        }
    };

    private final Random random = new Random(42);
    private long vanillaNanos;
    private long fastNanos;

    public static void main(String[] args) {
        new FastShapesTest().run();
    }

    private void run() {
        int sameClass = 0;
        int cases = 6000;
        for (int i = 0; i < cases; i++) {
            int grid = new int[]{2, 4, 8, 16, 16, 0}[i % 6];
            VoxelShape first = box(grid);
            VoxelShape[] others = new VoxelShape[1 + random.nextInt(9)];
            for (int n = 0; n < others.length; n++) {
                others[n] = random.nextInt(12) == 0 ? Shapes.empty() : box(grid);
            }
            long start = System.nanoTime();
            VoxelShape vanilla = Shapes.or(first, others);
            vanillaNanos += System.nanoTime() - start;
            start = System.nanoTime();
            VoxelShape fast = FastShapes.or(first, others, FACTORY);
            fastNanos += System.nanoTime() - start;
            same(vanilla, fast, "or #" + i);

            VoxelShape cut = Shapes.joinUnoptimized(vanilla, box(grid), BooleanOp.ONLY_FIRST);
            VoxelShape optimized = FastShapes.optimize(cut, FACTORY);
            same(cut.optimize(), optimized, "optimize #" + i);
            sameClass += cut.optimize().getClass() == optimized.getClass() ? 1 : 0;
        }
        check(FastShapes.optimize(Shapes.block(), FACTORY) == Shapes.block(), "a full block stays the shared full block");
        check(FastShapes.optimize(Shapes.empty(), FACTORY).isEmpty(), "empty stays empty");
        System.out.printf("OK: %d cases identical, same shape class in %d. vanilla %d ms, fast %d ms%n", cases, sameClass,
            vanillaNanos / 1_000_000, fastNanos / 1_000_000);
    }

    private VoxelShape box(int grid) {
        double[] low = new double[3];
        double[] high = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            double a = coordinate(grid);
            double b = coordinate(grid);
            while (Math.abs(a - b) < 1.0E-3) {
                b = coordinate(grid);
            }
            low[axis] = Math.min(a, b);
            high[axis] = Math.max(a, b);
        }
        return Shapes.box(low[0], low[1], low[2], high[0], high[1], high[2]);
    }

    // grid 0 = arbitrary position, can be outside the block
    private double coordinate(int grid) {
        return grid == 0 ? random.nextDouble() * 2 - 0.5 : random.nextInt(grid + 1) / (double) grid;
    }

    private static void same(VoxelShape expected, VoxelShape actual, String label) {
        check(!Shapes.joinIsNotEmpty(expected, actual, BooleanOp.NOT_SAME), label + " differs");
        check(expected.isEmpty() == actual.isEmpty(), label + " emptiness differs");
        if (!expected.isEmpty()) {
            check(expected.bounds().equals(actual.bounds()), label + " bounds differ: " + expected.bounds() + " / " + actual.bounds());
        }
        check(expected.toAabbs().size() == actual.toAabbs().size(), label + " box count differs");
    }
}
