package dev.swiftboot.game.startup;

import com.google.common.collect.Iterators;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;

/**
 * Forge's object holders grouped by registry. Older Forge versions ask every one of them after every registry, which
 * is millions of calls in a big pack.
 */
public final class HandlersByRegistry extends AbstractSet<Consumer<Predicate<ResourceLocation>>> {
    private static final String FORGE = "net.minecraftforge.registries.";

    // not called yet; the first call also checks that the registry exists
    private final Set<Consumer<Predicate<ResourceLocation>>> uncalled = new HashSet<>();
    private final Map<ResourceLocation, Set<Consumer<Predicate<ResourceLocation>>>> grouped = new HashMap<>();
    // could check anything, so always called
    private final Set<Consumer<Predicate<ResourceLocation>>> ungrouped = new HashSet<>();

    /** Skips handlers that are waiting for a registry the filter rejects. */
    public void forEach(Predicate<ResourceLocation> filter, Consumer<? super Consumer<Predicate<ResourceLocation>>> action) {
        for (Map.Entry<ResourceLocation, Set<Consumer<Predicate<ResourceLocation>>>> group : grouped.entrySet()) {
            if (filter.test(group.getKey())) {
                group.getValue().forEach(action);
            }
        }
        ungrouped.forEach(action);
        for (Consumer<Predicate<ResourceLocation>> handler : List.copyOf(uncalled)) {
            action.accept(handler);
            uncalled.remove(handler);
            ResourceLocation registry = registryOf(handler);
            (registry == null ? ungrouped : grouped.computeIfAbsent(registry, name -> new HashSet<>())).add(handler);
        }
    }

    // Forge's handlers return right after testing one registry if it's not theirs. Null if this one might do more.
    private static ResourceLocation registryOf(Consumer<Predicate<ResourceLocation>> handler) {
        if (!handler.getClass().getName().startsWith(FORGE)) {
            return null;
        }
        List<ResourceLocation> tested = new ArrayList<>(1);
        handler.accept(name -> {
            tested.add(name);
            return false;
        });
        return tested.size() == 1 ? tested.get(0) : null;
    }

    private Iterator<Set<Consumer<Predicate<ResourceLocation>>>> parts() {
        return Iterators.concat(grouped.values().iterator(), Iterators.forArray(ungrouped, uncalled));
    }

    @Override
    public boolean add(Consumer<Predicate<ResourceLocation>> handler) {
        return !contains(handler) && uncalled.add(handler);
    }

    @Override
    public boolean contains(Object handler) {
        return Iterators.any(parts(), part -> part.contains(handler));
    }

    @Override
    public boolean remove(Object handler) {
        return Iterators.any(parts(), part -> part.remove(handler));
    }

    @Override
    public Iterator<Consumer<Predicate<ResourceLocation>>> iterator() {
        return Iterators.concat(Iterators.transform(parts(), Set::iterator));
    }

    @Override
    public int size() {
        int size = 0;
        for (Iterator<Set<Consumer<Predicate<ResourceLocation>>>> parts = parts(); parts.hasNext(); ) {
            size += parts.next().size();
        }
        return size;
    }
}
