package dev.swiftboot.game;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import java.util.Arrays;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Unions many boxes on one shared grid. Vanilla adds them one by one and rebuilds the grid every time, which is
 * painfully slow for detailed shapes.
 */
public final class FastShapes {
    private static final double EPSILON = 1.0E-7;
    private static final int MAX_CUBE_GRID = 256;

    private FastShapes() {
    }

    public interface Factory {
        VoxelShape cube(DiscreteVoxelShape cells);

        VoxelShape array(DiscreteVoxelShape cells, DoubleArrayList xs, DoubleArrayList ys, DoubleArrayList zs);
    }

    public static VoxelShape optimize(VoxelShape shape, Factory factory) {
        Boxes boxes = new Boxes();
        shape.forAllBoxes(boxes::add);
        return boxes.union(factory);
    }

    public static VoxelShape or(VoxelShape first, VoxelShape[] others, Factory factory) {
        Boxes boxes = new Boxes();
        first.forAllBoxes(boxes::add);
        for (VoxelShape other : others) {
            other.forAllBoxes(boxes::add);
        }
        // the first union puts everything on one grid, optimize merges touching boxes again
        return boxes.count < 2 ? boxes.union(factory) : optimize(boxes.union(factory), factory);
    }

    private static final class Boxes {
        private double[] values = new double[6 * 8];
        private int count;

        void add(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
            int at = count++ * 6;
            if (at == values.length) {
                values = Arrays.copyOf(values, at * 2);
            }
            values[at] = minX;
            values[at + 1] = minY;
            values[at + 2] = minZ;
            values[at + 3] = maxX;
            values[at + 4] = maxY;
            values[at + 5] = maxZ;
        }

        VoxelShape union(Factory factory) {
            if (count == 0) {
                return Shapes.empty();
            }
            if (count == 1) {
                return Shapes.box(values[0], values[1], values[2], values[3], values[4], values[5]);
            }
            int sizeX = cubeSize(0);
            int sizeY = cubeSize(1);
            int sizeZ = cubeSize(2);
            // vanilla uses a cube grid when every box lines up with it and it stays small
            if (sizeX > 0 && sizeY > 0 && sizeZ > 0 && sizeX * sizeY * sizeZ <= MAX_CUBE_GRID) {
                return factory.cube(fill(even(sizeX), even(sizeY), even(sizeZ)));
            }
            double[] xs = coordinates(0);
            double[] ys = coordinates(1);
            double[] zs = coordinates(2);
            return factory.array(fill(xs, ys, zs), DoubleArrayList.wrap(xs), DoubleArrayList.wrap(ys), DoubleArrayList.wrap(zs));
        }

        // smallest grid (1, 2, 4 or 8 cells per block) that fits all boxes on this axis, 0 if none does
        private int cubeSize(int axis) {
            for (int size = 1; size <= 8; size *= 2) {
                if (fits(axis, size)) {
                    return size;
                }
            }
            return 0;
        }

        private boolean fits(int axis, int size) {
            for (int at = axis; at < count * 6; at += 3) {
                double value = values[at];
                double scaled = value * size;
                if (value < -EPSILON || value > 1.0 + EPSILON || Math.abs(scaled - Math.round(scaled)) >= EPSILON * size) {
                    return false;
                }
            }
            return true;
        }

        private static double[] even(int size) {
            double[] result = new double[size + 1];
            for (int i = 0; i <= size; i++) {
                result[i] = (double) i / size;
            }
            return result;
        }

        private double[] coordinates(int axis) {
            double[] all = new double[count * 2];
            for (int i = 0; i < all.length; i++) {
                all[i] = values[axis + i * 3];
            }
            Arrays.sort(all);
            int kept = 1;
            for (int i = 1; i < all.length; i++) {
                if (all[i] - all[kept - 1] > EPSILON) {
                    all[kept++] = all[i];
                }
            }
            return Arrays.copyOf(all, kept);
        }

        private DiscreteVoxelShape fill(double[] xs, double[] ys, double[] zs) {
            BitSetDiscreteVoxelShape cells = new BitSetDiscreteVoxelShape(xs.length - 1, ys.length - 1, zs.length - 1);
            for (int at = 0; at < count * 6; at += 6) {
                int minX = nearest(xs, values[at]);
                int minY = nearest(ys, values[at + 1]);
                int minZ = nearest(zs, values[at + 2]);
                int maxX = nearest(xs, values[at + 3]);
                int maxY = nearest(ys, values[at + 4]);
                int maxZ = nearest(zs, values[at + 5]);
                for (int x = minX; x < maxX; x++) {
                    for (int y = minY; y < maxY; y++) {
                        for (int z = minZ; z < maxZ; z++) {
                            cells.fill(x, y, z);
                        }
                    }
                }
            }
            return cells;
        }

        private static int nearest(double[] sorted, double value) {
            int found = Arrays.binarySearch(sorted, value);
            if (found >= 0) {
                return found;
            }
            int above = -found - 1;
            if (above == sorted.length) {
                return above - 1;
            }
            return above > 0 && value - sorted[above - 1] <= sorted[above] - value ? above - 1 : above;
        }
    }
}
