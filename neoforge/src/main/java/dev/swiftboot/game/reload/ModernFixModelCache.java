package dev.swiftboot.game.reload;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.embeddedt.modernfix.duck.IModelHoldingBlockState;

public final class ModernFixModelCache {
    private ModernFixModelCache() {
    }

    public static void clearAll() {
        BuiltInRegistries.BLOCK.stream().toList().parallelStream().forEach(ModernFixModelCache::clear);
    }

    private static void clear(Block block) {
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            if (state instanceof IModelHoldingBlockState holder && holder.mfix$getModel() != null) {
                holder.mfix$setModel(null);
            }
        }
    }
}
