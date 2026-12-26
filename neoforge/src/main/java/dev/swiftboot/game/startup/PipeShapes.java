package dev.swiftboot.game.startup;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Caches pipe shapes by connection type. Fluids and equivalent connections give pipes over 16,000 states but only a
 * few hundred different shapes.
 */
public final class PipeShapes {
    private final Map<Key, VoxelShape> cache = new ConcurrentHashMap<>();
    private final String separateConnection;

    /** @param separateConnection connection type with its own shape, null if they all look the same */
    public PipeShapes(String separateConnection) {
        this.separateConnection = separateConnection;
    }

    private record Key(double size, int connections) {
    }

    public VoxelShape get(BlockState state, double size, Supplier<VoxelShape> original) {
        Key key = new Key(size, connections(state));
        VoxelShape shape = cache.get(key);
        if (shape == null) {
            shape = original.get();
            cache.put(key, shape);
        }
        return shape;
    }

    // only the six sides are enum values, and a block's properties are always in the same order
    private int connections(BlockState state) {
        int connections = 1;
        for (Comparable<?> value : state.getValues().values()) {
            if (value instanceof Enum<?> side) {
                connections = connections * 3 + kind(side.name());
            }
        }
        return connections;
    }

    private int kind(String connection) {
        if (connection.equals("NONE")) {
            return 0;
        }
        return connection.equals(separateConnection) ? 2 : 1;
    }
}
