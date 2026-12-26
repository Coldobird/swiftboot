package dev.swiftboot.game.startup;

import com.google.common.collect.ImmutableMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Shares the 162 wall shapes between walls with the same dimensions. ModernFix does this too, but fails if a mod adds
 * a property to walls: it expects a shape for every state, and vanilla only fills in the default ones.
 */
public final class WallShapes {
    // empty = vanilla's result didn't match the expected pattern
    private static final Map<Dimensions, Optional<VoxelShape[]>> CACHE = new ConcurrentHashMap<>();
    private static final int COMBINATIONS = 2 * 3 * 3 * 3 * 3;

    private WallShapes() {
    }

    public record Dimensions(float postHalfWidth, float sideHalfWidth, float postHeight, float bottom, float lowHeight, float tallHeight) {
    }

    public static Map<BlockState, VoxelShape> get(Dimensions dimensions, BlockState defaultState) {
        Optional<VoxelShape[]> shapes = CACHE.get(dimensions);
        return shapes == null || shapes.isEmpty() ? null : build(defaultState, shapes.get());
    }

    public static void add(Dimensions dimensions, BlockState defaultState, Map<BlockState, VoxelShape> result) {
        CACHE.computeIfAbsent(dimensions, key -> {
            VoxelShape[] shapes = new VoxelShape[COMBINATIONS];
            forEachState(defaultState, (index, state) -> shapes[index] = result.get(state));
            for (VoxelShape shape : shapes) {
                if (shape == null) {
                    return Optional.empty();
                }
            }
            return build(defaultState, shapes).equals(result) ? Optional.of(shapes) : Optional.empty();
        });
    }

    private static Map<BlockState, VoxelShape> build(BlockState defaultState, VoxelShape[] shapes) {
        ImmutableMap.Builder<BlockState, VoxelShape> map = ImmutableMap.builderWithExpectedSize(COMBINATIONS * 2);
        forEachState(defaultState, (index, state) -> {
            map.put(state, shapes[index]);
            map.put(state.setValue(WallBlock.WATERLOGGED, true), shapes[index]);
        });
        return map.build();
    }

    private interface StateVisitor {
        void visit(int index, BlockState dryState);
    }

    // same order as vanilla's loops
    private static void forEachState(BlockState defaultState, StateVisitor visitor) {
        int index = 0;
        BlockState dry = defaultState.setValue(WallBlock.WATERLOGGED, false);
        for (Boolean up : WallBlock.UP.getPossibleValues()) {
            BlockState withUp = dry.setValue(WallBlock.UP, up);
            for (WallSide east : WallBlock.EAST_WALL.getPossibleValues()) {
                BlockState withEast = withUp.setValue(WallBlock.EAST_WALL, east);
                for (WallSide north : WallBlock.NORTH_WALL.getPossibleValues()) {
                    BlockState withNorth = withEast.setValue(WallBlock.NORTH_WALL, north);
                    for (WallSide west : WallBlock.WEST_WALL.getPossibleValues()) {
                        BlockState withWest = withNorth.setValue(WallBlock.WEST_WALL, west);
                        for (WallSide south : WallBlock.SOUTH_WALL.getPossibleValues()) {
                            visitor.visit(index++, withWest.setValue(WallBlock.SOUTH_WALL, south));
                        }
                    }
                }
            }
        }
    }
}
