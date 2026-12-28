package dev.swiftboot.game.reload;

import dev.swiftboot.game.menu.EarlyMenu;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

/** Checksums of Epic Fight's animation files, computed in advance on worker threads. */
public final class EpicFightHashes {
    private static volatile Map<ResourceLocation, String> prepared = Map.of();

    private EpicFightHashes() {
    }

    public static String get(ResourceLocation file) {
        return prepared.get(file);
    }

    public static void prepare(List<ResourceLocation> animations) {
        prepared = Map.of();
        MethodHandle hash;
        try {
            Class<?> animation = Class.forName("yesman.epicfight.api.animation.types.StaticAnimation");
            hash = MethodHandles.publicLookup().findStatic(animation, "getFileHash", MethodType.methodType(String.class, ResourceLocation.class));
        } catch (ReflectiveOperationException e) {
            return;
        }
        Map<ResourceLocation, String> hashes = new ConcurrentHashMap<>();
        // files in these folders belong to an animation and have no checksum
        List<ResourceLocation> files = animations.stream().filter(id -> !id.getPath().contains("/data/") && !id.getPath().contains("/pov/"))
            .map(id -> id.withPath("animmodels/animations/" + id.getPath() + ".json")).toList();
        // the menu needs the other cores first
        int done = 0;
        while (done < files.size() && EarlyMenu.isLoading() && !EarlyMenu.isMenuOpen()) {
            ResourceLocation file = files.get(done++);
            EarlyMenu.runAtLowPriority(() -> hash(file, hash, hashes));
        }
        files.subList(done, files.size()).parallelStream().forEach(file -> EarlyMenu.runAtLowPriority(() -> hash(file, hash, hashes)));
        prepared = hashes;
    }

    private static void hash(ResourceLocation file, MethodHandle hash, Map<ResourceLocation, String> hashes) {
        try {
            hashes.put(file, (String) hash.invokeExact(file));
        } catch (Throwable e) {
            // fails again where Epic Fight handles it
        }
    }

    public static void clear() {
        prepared = Map.of();
    }
}
