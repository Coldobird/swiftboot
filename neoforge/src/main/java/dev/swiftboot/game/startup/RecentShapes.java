package dev.swiftboot.game.startup;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Remembers the last few combined shapes. Some mods combine the exact same parts for every block state. */
public final class RecentShapes {
    private static final int MAX_ENTRIES = 16;
    private final Map<Parts, VoxelShape> recent = new LinkedHashMap<>(MAX_ENTRIES * 2, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Parts, VoxelShape> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    public synchronized VoxelShape combine(Collection<VoxelShape> parts, Supplier<VoxelShape> combine) {
        return recent.computeIfAbsent(new Parts(parts.toArray(VoxelShape[]::new)), key -> combine.get());
    }

    // identity comparison in order; shapes are immutable
    private static final class Parts {
        private final VoxelShape[] parts;
        private final int hash;

        Parts(VoxelShape[] parts) {
            this.parts = parts;
            int hash = 1;
            for (VoxelShape part : parts) {
                hash = hash * 31 + System.identityHashCode(part);
            }
            this.hash = hash;
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Parts that) || that.parts.length != parts.length) {
                return false;
            }
            for (int i = 0; i < parts.length; i++) {
                if (parts[i] != that.parts[i]) {
                    return false;
                }
            }
            return true;
        }
    }
}
