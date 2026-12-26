package net.minecraft.world.phys.shapes;

import static dev.swiftboot.TestUtil.check;

import dev.swiftboot.game.FastJoin;
import java.util.BitSet;
import java.util.List;
import java.util.Random;
import net.minecraft.core.Direction.Axis;

/** Compares FastJoin with the vanilla join, cell by cell. In this package to access vanilla's mergers. */
public final class FastJoinTest {
    private static final List<BooleanOp> OPERATORS = List.of(BooleanOp.OR, BooleanOp.ONLY_FIRST, BooleanOp.AND, BooleanOp.NOT_SAME, BooleanOp.ONLY_SECOND);
    private final Random random = new Random(7);
    private long vanillaNanos;
    private long fastNanos;

    public static void main(String[] args) {
        FastJoinTest test = new FastJoinTest();
        test.run(4000);
        test.vanillaNanos = test.fastNanos = 0;
        test.run(20000);
        System.out.printf("OK: 24000 joins identical. vanilla %d ms, fast %d ms%n", test.vanillaNanos / 1_000_000, test.fastNanos / 1_000_000);
    }

    private void run(int cases) {
        for (int i = 0; i < cases; i++) {
            int grid = new int[]{2, 4, 16, 16, 0}[i % 5];
            VoxelShape first = shape(grid);
            VoxelShape second = shape(i % 7 == 0 ? 0 : grid);
            compare(first, second, random.nextBoolean() ? BooleanOp.OR : OPERATORS.get(random.nextInt(OPERATORS.size())), i);
        }
    }

    private void compare(VoxelShape first, VoxelShape second, BooleanOp op, int number) {
        if (first.isEmpty() || second.isEmpty()) {
            return;
        }
        boolean keepFirst = op.apply(true, false);
        boolean keepSecond = op.apply(false, true);
        IndexMerger xs = Shapes.createIndexMerger(1, first.getCoords(Axis.X), second.getCoords(Axis.X), keepFirst, keepSecond);
        IndexMerger ys = Shapes.createIndexMerger(xs.size() - 1, first.getCoords(Axis.Y), second.getCoords(Axis.Y), keepFirst, keepSecond);
        IndexMerger zs = Shapes.createIndexMerger((xs.size() - 1) * (ys.size() - 1), first.getCoords(Axis.Z), second.getCoords(Axis.Z), keepFirst, keepSecond);
        FastJoin.Cells firstCells = cells(first.shape);
        FastJoin.Cells secondCells = cells(second.shape);
        long start = System.nanoTime();
        BitSetDiscreteVoxelShape vanilla = BitSetDiscreteVoxelShape.join(first.shape, second.shape, xs, ys, zs, op);
        long middle = System.nanoTime();
        BitSet cells = new BitSet(vanilla.getXSize() * vanilla.getYSize() * vanilla.getZSize());
        int[] bounds = FastJoin.join(firstCells, secondCells, steps(xs), steps(ys), steps(zs), op, cells, vanilla.getYSize(), vanilla.getZSize());
        fastNanos += System.nanoTime() - middle;
        vanillaNanos += middle - start;
        for (int x = 0; x < vanilla.getXSize(); x++) {
            for (int y = 0; y < vanilla.getYSize(); y++) {
                for (int z = 0; z < vanilla.getZSize(); z++) {
                    check(vanilla.isFull(x, y, z) == cells.get((x * vanilla.getYSize() + y) * vanilla.getZSize() + z), "cell of join " + number);
                }
            }
        }
        for (Axis axis : Axis.values()) {
            check(vanilla.firstFull(axis) == bounds[axis.ordinal()], "first cell of join " + number);
            check(vanilla.lastFull(axis) == bounds[axis.ordinal() + 3] + 1, "last cell of join " + number);
        }
    }

    // like the mixin, but uses the public getter instead of the private BitSet
    private FastJoin.Cells cells(DiscreteVoxelShape shape) {
        BitSet bits = new BitSet();
        for (int x = 0; x < shape.getXSize(); x++) {
            for (int y = 0; y < shape.getYSize(); y++) {
                for (int z = 0; z < shape.getZSize(); z++) {
                    bits.set((x * shape.getYSize() + y) * shape.getZSize() + z, shape.isFull(x, y, z));
                }
            }
        }
        return new FastJoin.Cells(shape, random.nextInt(4) > 0 ? bits : null);
    }

    private static FastJoin.Steps steps(IndexMerger merger) {
        FastJoin.Steps steps = new FastJoin.Steps(Math.max(merger.size() - 1, 0));
        merger.forMergedIndexes(steps::add);
        return steps;
    }

    private VoxelShape shape(int grid) {
        VoxelShape shape = box(grid);
        for (int i = random.nextInt(8); i > 0; i--) {
            shape = Shapes.joinUnoptimized(shape, box(grid), BooleanOp.OR);
        }
        return shape;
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

    private double coordinate(int grid) {
        return grid == 0 ? random.nextDouble() * 2 - 0.5 : random.nextInt(grid + 1) / (double) grid;
    }
}
