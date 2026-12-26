package dev.swiftboot.game;

import java.util.Arrays;
import java.util.BitSet;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;

/** Joins two voxel shapes with plain loops. Vanilla uses three nested callbacks per cell. */
public final class FastJoin {
    /** For each result cell along one axis, the matching cell in both source shapes. */
    public static final class Steps {
        private int[] first;
        private int[] second;
        private int[] result;
        private int count;

        public Steps(int expected) {
            first = new int[expected];
            second = new int[expected];
            result = new int[expected];
        }

        public boolean add(int firstCell, int secondCell, int resultCell) {
            if (count == first.length) {
                int size = count * 2 + 1;
                first = Arrays.copyOf(first, size);
                second = Arrays.copyOf(second, size);
                result = Arrays.copyOf(result, size);
            }
            first[count] = firstCell;
            second[count] = secondCell;
            result[count++] = resultCell;
            return true;
        }

        private boolean isDense() {
            for (int i = 0; i < count; i++) {
                if (result[i] != i) {
                    return false;
                }
            }
            return true;
        }

        // [first result cell for each source cell..., end of the last one...], -1 if there is none
        private static int[] ranges(int[] source, int count, int size) {
            int[] ranges = new int[size * 2];
            Arrays.fill(ranges, -1);
            for (int i = 0; i < count; i++) {
                int cell = source[i];
                if (cell >= 0 && cell < size) {
                    if (ranges[cell] < 0) {
                        ranges[cell] = i;
                    }
                    ranges[size + cell] = i + 1;
                }
            }
            return ranges;
        }
    }

    /** Voxels of one shape. Vanilla shapes are read directly from their BitSet. */
    public static final class Cells {
        private final DiscreteVoxelShape shape;
        private final BitSet bits;
        private final int sizeX;
        private final int sizeY;
        private final int sizeZ;

        /** @param bits voxels in vanilla order, or null to query the shape */
        public Cells(DiscreteVoxelShape shape, BitSet bits) {
            this.shape = shape;
            this.bits = bits;
            sizeX = shape.getXSize();
            sizeY = shape.getYSize();
            sizeZ = shape.getZSize();
        }

        // cells outside the shape are empty
        private void read(int x, int y, int[] zs, int count, boolean[] row) {
            boolean inside = x >= 0 && y >= 0 && x < sizeX && y < sizeY;
            int start = (x * sizeY + y) * sizeZ;
            for (int i = 0; i < count; i++) {
                int z = zs[i];
                row[i] = inside && z >= 0 && z < sizeZ && (bits == null ? shape.isFull(x, y, z) : bits.get(start + z));
            }
        }
    }

    private FastJoin() {
    }

    // ORs one row of a shape into the result, one run of set bits at a time
    private static void addRow(Cells cells, int x, int y, int[] ranges, BitSet result, int resultStart) {
        if (x < 0 || y < 0 || x >= cells.sizeX || y >= cells.sizeY) {
            return;
        }
        int start = (x * cells.sizeY + y) * cells.sizeZ;
        int end = start + cells.sizeZ;
        for (int from = cells.bits.nextSetBit(start); from >= 0 && from < end; ) {
            int to = Math.min(cells.bits.nextClearBit(from), end);
            // cells thinner than vanilla's epsilon don't exist in the result
            int first = from - start;
            int last = to - start - 1;
            while (first <= last && ranges[first] < 0) {
                first++;
            }
            while (last > first && ranges[last] < 0) {
                last--;
            }
            if (first <= last) {
                result.set(resultStart + ranges[first], resultStart + ranges[cells.sizeZ + last]);
            }
            from = cells.bits.nextSetBit(to);
        }
    }

    private static int[] union(Cells first, Cells second, Steps xs, Steps ys, Steps zs, BitSet result, int sizeY, int sizeZ) {
        int[] bounds = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        int[] firstRanges = Steps.ranges(zs.first, zs.count, first.sizeZ);
        int[] secondRanges = Steps.ranges(zs.second, zs.count, second.sizeZ);
        for (int x = 0; x < xs.count; x++) {
            for (int y = 0; y < ys.count; y++) {
                int start = (x * sizeY + y) * sizeZ;
                addRow(first, xs.first[x], ys.first[y], firstRanges, result, start);
                addRow(second, xs.second[x], ys.second[y], secondRanges, result, start);
                int low = result.nextSetBit(start);
                if (low >= 0 && low < start + sizeZ) {
                    bounds[0] = Math.min(bounds[0], x);
                    bounds[1] = Math.min(bounds[1], y);
                    bounds[2] = Math.min(bounds[2], low - start);
                    bounds[3] = Math.max(bounds[3], x);
                    bounds[4] = Math.max(bounds[4], y);
                    bounds[5] = Math.max(bounds[5], result.previousSetBit(start + sizeZ - 1) - start);
                }
            }
        }
        return bounds;
    }

    /** Fills {@code result} and returns the bounds the way vanilla stores them: min x, y, z, then max x, y, z. */
    public static int[] join(Cells first, Cells second, Steps xs, Steps ys, Steps zs, BooleanOp op, BitSet result, int sizeY, int sizeZ) {
        boolean both = op.apply(true, true);
        boolean onlyFirst = op.apply(true, false);
        boolean onlySecond = op.apply(false, true);
        boolean neither = op.apply(false, false);
        if (both && onlyFirst && onlySecond && !neither && first.bits != null && second.bits != null
            && xs.isDense() && ys.isDense() && zs.isDense()) {
            return union(first, second, xs, ys, zs, result, sizeY, sizeZ);
        }
        int[] bounds = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        boolean[] firstRow = new boolean[zs.count];
        boolean[] secondRow = new boolean[zs.count];
        for (int i = 0; i < xs.count; i++) {
            int x = xs.result[i];
            for (int j = 0; j < ys.count; j++) {
                int y = ys.result[j];
                first.read(xs.first[i], ys.first[j], zs.first, zs.count, firstRow);
                second.read(xs.second[i], ys.second[j], zs.second, zs.count, secondRow);
                int start = (x * sizeY + y) * sizeZ;
                boolean any = false;
                for (int k = 0; k < zs.count; k++) {
                    boolean full;
                    if (firstRow[k]) {
                        full = secondRow[k] ? both : onlyFirst;
                    } else {
                        full = secondRow[k] ? onlySecond : neither;
                    }
                    if (full) {
                        int z = zs.result[k];
                        result.set(start + z);
                        bounds[2] = Math.min(bounds[2], z);
                        bounds[5] = Math.max(bounds[5], z);
                        any = true;
                    }
                }
                if (any) {
                    bounds[0] = Math.min(bounds[0], x);
                    bounds[1] = Math.min(bounds[1], y);
                    bounds[3] = Math.max(bounds[3], x);
                    bounds[4] = Math.max(bounds[4], y);
                }
            }
        }
        return bounds;
    }
}
