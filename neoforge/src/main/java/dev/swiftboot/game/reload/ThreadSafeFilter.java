package dev.swiftboot.game.reload;

import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;

/** Marks a file filter that may run on several threads. Filters from other mods might not be thread-safe. */
public record ThreadSafeFilter(Predicate<ResourceLocation> filter) implements Predicate<ResourceLocation> {
    @Override
    public boolean test(ResourceLocation file) {
        return filter.test(file);
    }
}
