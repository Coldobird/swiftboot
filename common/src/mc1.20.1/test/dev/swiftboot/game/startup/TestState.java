package dev.swiftboot.game.startup;

import com.google.common.collect.ImmutableMap;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;

final class TestState extends StateHolder<String, TestState> {
    TestState(String owner, ImmutableMap<Property<?>, Comparable<?>> values, MapCodec<TestState> codec) {
        super(owner, values, codec);
    }
}
