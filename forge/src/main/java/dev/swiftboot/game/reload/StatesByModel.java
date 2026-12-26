package dev.swiftboot.game.reload;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Looks up the block state for a model. A block's states are listed when its first model is looked up. */
public final class StatesByModel {
    private final Map<Block, Map<ModelResourceLocation, BlockState>> byBlock = new ConcurrentHashMap<>();

    /** Null if the model doesn't belong to a block state. */
    public BlockState get(ModelResourceLocation model) {
        ResourceLocation id = new ResourceLocation(model.getNamespace(), model.getPath());
        return BuiltInRegistries.BLOCK.getOptional(id)
            .map(block -> byBlock.computeIfAbsent(block, key -> list(id, key)).get(model))
            .orElse(null);
    }

    private static Map<ModelResourceLocation, BlockState> list(ResourceLocation id, Block block) {
        Map<ModelResourceLocation, BlockState> states = new HashMap<>();
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            states.put(BlockModelShaper.stateToModelLocation(id, state), state);
        }
        return states;
    }
}
