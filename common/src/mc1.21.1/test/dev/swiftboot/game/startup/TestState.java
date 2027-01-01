package dev.swiftboot.game.startup;

import com.mojang.serialization.MapCodec;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;

final class TestState extends StateHolder<String, TestState> {
    TestState(String owner, Reference2ObjectArrayMap<Property<?>, Comparable<?>> values, MapCodec<TestState> codec) {
        super(owner, values, codec);
    }
}
