package dev.swiftboot.game.reload;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.FallbackResourceManager;

/** Lists all namespaces in parallel, vanilla does one after another. */
public final class NamespaceListing {
    private NamespaceListing() {
    }

    public static <T> Map<ResourceLocation, T> collect(
        Collection<FallbackResourceManager> namespaces, Function<FallbackResourceManager, Map<ResourceLocation, T>> list) {
        List<Map<ResourceLocation, T>> found = List.copyOf(namespaces).parallelStream().map(list).toList();
        Map<ResourceLocation, T> all = new TreeMap<>();
        found.forEach(all::putAll);
        return all;
    }
}
