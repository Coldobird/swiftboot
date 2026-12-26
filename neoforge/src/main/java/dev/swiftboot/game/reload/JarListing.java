package dev.swiftboot.game.reload;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;

/** Lists a mod's resources using the jar index from the early part of the mod (JarFiles). */
public final class JarListing {
    @SuppressWarnings("unchecked")
    private static final BiFunction<Path, String, List<String>> FILES =
        (BiFunction<Path, String, List<String>>) System.getProperties().get("swiftboot.jarFiles");

    private JarListing() {
    }

    /** Same result as PathPackResources.listPath. False if the caller has to do it. */
    public static boolean list(String namespace, Path root, List<String> folder, PackResources.ResourceOutput output) {
        List<String> names = FILES == null ? null : FILES.apply(root, String.join("/", folder));
        if (names == null) {
            return false;
        }
        for (String name : names) {
            ResourceLocation location = ResourceLocation.tryBuild(namespace, name);
            if (location == null) {
                Util.logAndPauseIfInIde(String.format(Locale.ROOT, "Invalid path in pack: %s:%s, ignoring", namespace, name));
            } else {
                output.accept(location, () -> Files.newInputStream(root.resolve(name)));
            }
        }
        return true;
    }
}
