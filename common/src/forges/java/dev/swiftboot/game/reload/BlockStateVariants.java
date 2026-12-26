package dev.swiftboot.game.reload;

import com.google.common.collect.Lists;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;

/** Model variant names of block states, e.g. {@code facing=north,lit=true}. */
final class BlockStateVariants {
    private final Map<Property<?>, Set<String>> namedValues = new ConcurrentHashMap<>();

    Stream<String> of(Block block) {
        List<List<String>> options = new ArrayList<>();
        for (Property<?> property : properties(block)) {
            options.add(List.copyOf(namedValues(property)));
        }
        return Lists.cartesianProduct(options).stream().map(values -> String.join(",", values));
    }

    /** False if no block can have this variant. */
    static boolean isPossible(String variant) {
        return variant.isEmpty() || variant.indexOf('=') >= 0;
    }

    boolean contains(Block block, String variant) {
        Collection<Property<?>> properties = properties(block);
        if (properties.isEmpty()) {
            return variant.isEmpty();
        }
        if (variant.indexOf('=') < 0) {
            return false;
        }
        String[] parts = variant.split(",", -1);
        if (parts.length != properties.size()) {
            return false;
        }
        int at = 0;
        for (Property<?> property : properties) {
            if (!namedValues(property).contains(parts[at++])) {
                return false;
            }
        }
        return true;
    }

    private static Collection<Property<?>> properties(Block block) {
        return block.defaultBlockState().getValues().keySet();
    }

    private Set<String> namedValues(Property<?> property) {
        return namedValues.computeIfAbsent(property, BlockStateVariants::nameValues);
    }

    private static <T extends Comparable<T>> Set<String> nameValues(Property<T> property) {
        Set<String> names = new LinkedHashSet<>();
        for (T value : property.getPossibleValues()) {
            names.add((property.getName() + "=" + property.getName(value)).toLowerCase(Locale.ROOT));
        }
        return names;
    }
}
