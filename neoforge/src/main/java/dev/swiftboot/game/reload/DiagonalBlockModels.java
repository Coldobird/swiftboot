package dev.swiftboot.game.reload;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/** Finds the models Diagonal Blocks changes. It ignores all the others it's given. */
public final class DiagonalBlockModels {
    private static final String CALLBACK_OWNER = "fuzs.diagonalblocks.client.DiagonalBlocksClient$$Lambda";
    private static final String BLOCK_TYPE = "fuzs.diagonalblocks.api.v2.DiagonalBlockType";

    private DiagonalBlockModels() {
    }

    /** Empty if the callback isn't from Diagonal Blocks or we can't tell which blocks it wants. */
    public static Optional<Set<ModelResourceLocation>> changedBy(Object callback) {
        if (!callback.getClass().getName().startsWith(CALLBACK_OWNER)) {
            return Optional.empty();
        }
        try {
            List<Block> blocks = new ArrayList<>();
            Class<?> type = Class.forName(BLOCK_TYPE);
            for (Object diagonalType : (Collection<?>) type.getField("TYPES").get(null)) {
                Map<?, ?> diagonalByBase = (Map<?, ?>) type.getMethod("getBlockConversions").invoke(diagonalType);
                diagonalByBase.values().forEach(block -> blocks.add((Block) block));
            }
            return Optional.of(blocks.parallelStream().flatMap(DiagonalBlockModels::modelsOf).collect(Collectors.toSet()));
        } catch (ReflectiveOperationException | ClassCastException e) {
            return Optional.empty();
        }
    }

    /** The locations of all block states, in the order of the blocks. */
    public static List<ModelResourceLocation> ofAllBlocks() {
        return BuiltInRegistries.BLOCK.stream().toList().parallelStream().flatMap(DiagonalBlockModels::statesOf).toList();
    }

    private static Stream<ModelResourceLocation> statesOf(Block block) {
        return block.getStateDefinition().getPossibleStates().stream().map(BlockModelShaper::stateToModelLocation);
    }

    private static Stream<ModelResourceLocation> modelsOf(Block block) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return BuiltInRegistries.ITEM.containsKey(id) ? Stream.concat(statesOf(block), Stream.of(ModelResourceLocation.inventory(id))) : statesOf(block);
    }
}
