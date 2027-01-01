package dev.swiftboot.game.startup;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

public final class StateCombinationsTest {
    public static void main(String[] args) {
        Random random = new Random(3);
        int states = 0;
        int rounds = 400;
        for (int round = 0; round < rounds; round++) {
            StateDefinition<String, TestState> definition = definition(random);
            List<List<Map.Entry<Property<?>, Comparable<?>>>> expected = new ArrayList<>();
            for (TestState state : definition.getPossibleStates()) {
                List<Map.Entry<Property<?>, Comparable<?>>> values = new ArrayList<>();
                state.getValues().forEach((property, value) -> values.add(Map.entry(property, value)));
                expected.add(values);
            }
            List<List<Map.Entry<Property<?>, Comparable<?>>>> actual = new ArrayList<>();
            StateCombinations.forEach(definition.getProperties(), values -> actual.add(entries(values)));
            if (!expected.equals(actual)) {
                throw new AssertionError("round " + round + ": " + definition);
            }
            states += expected.size();
        }
        System.out.println("OK: " + states + " states of " + rounds + " definitions identical and in the same order");
    }

    private static List<Map.Entry<Property<?>, Comparable<?>>> entries(List<Pair<Property<?>, Comparable<?>>> values) {
        List<Map.Entry<Property<?>, Comparable<?>>> entries = new ArrayList<>();
        values.forEach(value -> entries.add(Map.entry(value.getFirst(), value.getSecond())));
        return entries;
    }

    private static StateDefinition<String, TestState> definition(Random random) {
        StateDefinition.Builder<String, TestState> builder = new StateDefinition.Builder<>("test");
        int count = random.nextInt(6);
        for (int i = 0; i < count; i++) {
            String name = (char) ('a' + random.nextInt(26)) + "_" + i;
            builder.add(switch (random.nextInt(4)) {
                case 0 -> BooleanProperty.create(name);
                case 1 -> IntegerProperty.create(name, 0, 1 + random.nextInt(4));
                case 2 -> DirectionProperty.create(name);
                default -> EnumProperty.create(name, Direction.Axis.class);
            });
        }
        return builder.create(owner -> null, TestState::new);
    }
}
