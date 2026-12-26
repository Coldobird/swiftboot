package dev.swiftboot.game.startup;

import com.mojang.datafixers.util.Pair;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * All combinations of property values in vanilla order (first property changes slowest). Vanilla builds these with
 * nested streams that copy a growing list for every property and value.
 */
public final class StateCombinations {
    private StateCombinations() {
    }

    public static void forEach(Collection<Property<?>> properties, Consumer<List<Pair<Property<?>, Comparable<?>>>> action) {
        Pair<Property<?>, Comparable<?>>[][] options = options(properties);
        Pair<Property<?>, Comparable<?>>[] current = newPairs(options.length);
        int[] position = new int[options.length];
        for (int i = 0; i < options.length; i++) {
            if (options[i].length == 0) {
                return;
            }
            current[i] = options[i][0];
        }
        int changed;
        do {
            action.accept(Arrays.asList(current.clone()));
            changed = options.length - 1;
            while (changed >= 0 && ++position[changed] == options[changed].length) {
                position[changed] = 0;
                current[changed] = options[changed][0];
                changed--;
            }
            if (changed >= 0) {
                current[changed] = options[changed][position[changed]];
            }
        } while (changed >= 0);
    }

    private static Pair<Property<?>, Comparable<?>>[][] options(Collection<Property<?>> properties) {
        @SuppressWarnings({"unchecked", "rawtypes"})
        Pair<Property<?>, Comparable<?>>[][] options = new Pair[properties.size()][];
        int index = 0;
        for (Property<?> property : properties) {
            Collection<? extends Comparable<?>> values = property.getPossibleValues();
            Pair<Property<?>, Comparable<?>>[] pairs = newPairs(values.size());
            int next = 0;
            for (Comparable<?> value : values) {
                pairs[next++] = Pair.of(property, value);
            }
            options[index++] = pairs;
        }
        return options;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Pair<Property<?>, Comparable<?>>[] newPairs(int size) {
        return new Pair[size];
    }
}
