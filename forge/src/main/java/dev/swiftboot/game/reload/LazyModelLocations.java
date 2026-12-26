package dev.swiftboot.game.reload;

import com.google.common.collect.Iterators;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/**
 * All block state model locations plus whatever was added. A big pack has over a million, so they're only built if a
 * mod iterates over them.
 */
public final class LazyModelLocations extends AbstractSet<ResourceLocation> {
    private static final int KEEP_SECONDS = 30;
    private static volatile ModelResourceLocation[] cachedBlockStates;

    private final BlockStateVariants variants = new BlockStateVariants();
    private final Set<ResourceLocation> added = new ObjectLinkedOpenHashSet<>();

    public Set<ResourceLocation> only(Predicate<ResourceLocation> ids) {
        Set<ResourceLocation> matching = new ObjectLinkedOpenHashSet<>();
        stream(ids).forEach(matching::add);
        return matching;
    }

    private Stream<ResourceLocation> stream(Predicate<ResourceLocation> ids) {
        Stream<ResourceLocation> blockStates = BuiltInRegistries.BLOCK.entrySet().stream()
            .filter(entry -> ids.test(entry.getKey().location()))
            .flatMap(this::blockStates);
        return Stream.concat(blockStates, added.stream().filter(ids));
    }

    private Stream<ModelResourceLocation> blockStates(Map.Entry<ResourceKey<Block>, Block> block) {
        return variants.of(block.getValue()).map(variant -> new ModelResourceLocation(block.getKey().location(), variant));
    }

    private ModelResourceLocation[] allBlockStates() {
        ModelResourceLocation[] locations = cachedBlockStates;
        if (locations == null || locations.length != countBlockStates()) {
            locations = List.copyOf(BuiltInRegistries.BLOCK.entrySet()).parallelStream()
                .flatMap(this::blockStates).toArray(ModelResourceLocation[]::new);
            cachedBlockStates = locations;
            CompletableFuture.delayedExecutor(KEEP_SECONDS, TimeUnit.SECONDS).execute(() -> cachedBlockStates = null);
        }
        return locations;
    }

    @Override
    public Iterator<ResourceLocation> iterator() {
        return Iterators.concat(Iterators.forArray(allBlockStates()), Iterators.unmodifiableIterator(added.iterator()));
    }

    @Override
    public int size() {
        return countBlockStates() + added.size();
    }

    private static int countBlockStates() {
        int blockStates = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            blockStates += block.getStateDefinition().getPossibleStates().size();
        }
        return blockStates;
    }

    @Override
    public boolean contains(Object candidate) {
        return candidate instanceof ResourceLocation location && (added.contains(location) || isBlockState(location));
    }

    @Override
    public boolean add(ResourceLocation location) {
        return !added.contains(location) && !isBlockState(location) && added.add(location);
    }

    private boolean isBlockState(ResourceLocation location) {
        // a model location never equals the plain block id used in the registry
        return location instanceof ModelResourceLocation model
            && BuiltInRegistries.BLOCK.getOptional(new ResourceLocation(model.getNamespace(), model.getPath()))
                .filter(block -> variants.contains(block, model.getVariant())).isPresent();
    }
}
