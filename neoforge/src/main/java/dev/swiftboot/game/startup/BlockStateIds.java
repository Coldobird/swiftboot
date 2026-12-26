package dev.swiftboot.game.startup;

import dev.swiftboot.game.startup.mixin.IdMapperAccessor;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.Block;

public final class BlockStateIds {
    private BlockStateIds() {
    }

    /** Presizes the block state id map. It would otherwise rehash about ten times while a million states are added. */
    public static void reserve(Registry<Block> blocks) {
        Object registry = Block.BLOCK_STATE_REGISTRY;
        if (registry instanceof IdMapperAccessor accessor && accessor.swiftboot$getIds() instanceof Reference2IntOpenHashMap<?> ids) {
            int states = 0;
            for (Block block : blocks) {
                states += block.getStateDefinition().getPossibleStates().size();
            }
            ids.ensureCapacity(states);
        }
    }
}
