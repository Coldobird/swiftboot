package dev.swiftboot.game.reload;

import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;

public record ThreadSafeFilter(Predicate<ResourceLocation> filter) implements Predicate<ResourceLocation> {
    @Override
    public boolean test(ResourceLocation file) {
        return filter.test(file);
    }
}
