package dev.swiftboot.early;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.function.BiFunction;
import net.minecraftforge.forgespi.language.IModInfo;

/**
 * Forge 1.20.1 constructs all mods at the same time, even if one requires another. A faster start changes who is first, and
 * some addons fail when the mod they extend isn't there yet. Here a mod waits for those it requires, like on NeoForge.
 * Of the mods that can start, the first in Forge's order is next: one that had to wait isn't put behind all others. Event
 * handlers run in the order the mods were constructed, and mods can depend on that without knowing.
 */
final class ConstructionOrder implements BiFunction<Executor, IModInfo, Executor> {
    // nearly every mod requires these, but Forge never let them wait
    private static final Set<String> PLATFORM = Set.of("minecraft", "forge");
    // Its constructor loads the plugins of all mods, and some of those need their own mod. So it waits for the others.
    private static final String JEI = "jei";

    private final Map<String, CompletableFuture<Void>> constructed = new ConcurrentHashMap<>();
    // JEI and what waits for it
    private final Set<String> afterOthers = ConcurrentHashMap.newKeySet();
    private final PriorityBlockingQueue<Construction> ready = new PriorityBlockingQueue<>();
    private int mods;

    /** One mod's task and its position in Forge's order. */
    private record Construction(int position, Runnable task) implements Comparable<Construction> {
        @Override
        public int compareTo(Construction other) {
            return Integer.compare(position, other.position);
        }
    }

    /** Called for each mod in Forge's sorted order. Only earlier mods are waited for, so there can't be a circle. */
    @Override
    public Executor apply(Executor workers, IModInfo mod) {
        String id = mod.getModId();
        List<String> required = mod.getDependencies().stream()
            .filter(dependency -> dependency.isMandatory() && dependency.getOrdering() != IModInfo.Ordering.BEFORE)
            .map(IModInfo.ModVersion::getModId)
            .filter(other -> !PLATFORM.contains(other) && constructed.containsKey(other))
            .toList();
        if (id.equals(JEI) || required.stream().anyMatch(afterOthers::contains)) {
            afterOthers.add(id);
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        constructed.put(id, done);
        int position = mods++;
        return task -> {
            Construction construction = new Construction(position, () -> {
                try {
                    task.run();
                } finally {
                    // also after an error, Forge reports it once all mods had their turn
                    done.complete(null);
                }
            });
            Runnable start = () -> {
                ready.add(construction);
                // one call for each added mod, so there is always one left to take
                workers.execute(() -> ready.remove().task().run());
            };
            all(required.stream().map(constructed::get).toList()).thenRun(id.equals(JEI) ? () -> afterOthers(start) : start);
        };
    }

    // More mods can have been added meanwhile. With only a few mods, JEI can still start before Forge has added them all, as
    // without Swiftboot.
    private void afterOthers(Runnable start) {
        List<CompletableFuture<Void>> others = constructed.entrySet().stream()
            .filter(mod -> !afterOthers.contains(mod.getKey()) && !mod.getValue().isDone())
            .map(Map.Entry::getValue)
            .toList();
        if (others.isEmpty()) {
            start.run();
        } else {
            all(others).thenRun(() -> afterOthers(start));
        }
    }

    private static CompletableFuture<Void> all(List<CompletableFuture<Void>> mods) {
        return CompletableFuture.allOf(mods.toArray(CompletableFuture[]::new));
    }
}
