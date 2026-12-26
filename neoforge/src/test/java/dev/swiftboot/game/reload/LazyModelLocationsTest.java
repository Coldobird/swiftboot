package dev.swiftboot.game.reload;

import static dev.swiftboot.TestUtil.check;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.loading.LoadingModList;

public final class LazyModelLocationsTest {
    private static final ModelResourceLocation ITEM = ModelResourceLocation.inventory(ResourceLocation.withDefaultNamespace("stick"));
    private final LazyModelLocations lazy = new LazyModelLocations();
    private final Set<ModelResourceLocation> eager = new LinkedHashSet<>();

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        // NeoForge looks up extra feature flags in the mod list while filling the registries
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        new LazyModelLocationsTest().run();
    }

    private void run() {
        for (Block block : BuiltInRegistries.BLOCK) {
            block.getStateDefinition().getPossibleStates().forEach(state -> eager.add(BlockModelShaper.stateToModelLocation(state)));
        }
        requireEqualSets();
        for (ModelResourceLocation location : List.copyOf(eager)) {
            check(!lazy.add(location), "added a known location " + location);
        }
        check(lazy.add(ITEM) && !lazy.add(ITEM), "an item location is added once");
        eager.add(ITEM);
        requireEqualSets();
        for (String variant : List.of("", "facing=north", "facing=north,", "half=top,facing=north", "axis=q", "axis=X", "inventory")) {
            for (String block : List.of("oak_log", "stone", "missing_block")) {
                ModelResourceLocation odd = new ModelResourceLocation(ResourceLocation.withDefaultNamespace(block), variant);
                check(lazy.contains(odd) == eager.contains(odd), "contains " + odd);
            }
        }
        Set<ModelResourceLocation> logs = new LinkedHashSet<>(eager);
        logs.removeIf(location -> !location.id().getPath().endsWith("_log"));
        check(lazy.only(id -> id.getPath().endsWith("_log")).equals(logs), "only the chosen blocks");
        System.out.println("LazyModelLocationsTest: " + eager.size() + " locations are equal");
    }

    private void requireEqualSets() {
        Set<ModelResourceLocation> listed = new LinkedHashSet<>(lazy);
        check(listed.equals(eager), "same locations");
        check(lazy.size() == eager.size(), "size " + lazy.size() + " instead of " + eager.size());
        check(eager.stream().allMatch(lazy::contains), "contains every location");
    }
}
