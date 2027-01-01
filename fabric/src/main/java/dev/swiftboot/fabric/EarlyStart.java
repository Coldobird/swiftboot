package dev.swiftboot.fabric;

import dev.swiftboot.early.LaunchHooks;
import dev.swiftboot.early.ModClassPath;
import dev.swiftboot.early.Startup;
import dev.swiftboot.fabric.loading.ClassesAhead;
import dev.swiftboot.fabric.loading.KnotLoader;
import dev.swiftboot.fabric.network.EarlyRequests;
import dev.swiftboot.game.InstalledMods;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.LanguageAdapterException;
import net.fabricmc.loader.api.ModContainer;

/**
 * Not a real language adapter. Fabric creates these right after mod discovery and before Mixin starts, so it's the
 * earliest a mod can run code.
 */
public final class EarlyStart implements LanguageAdapter {
    public EarlyStart() {
        FabricLoader loader = FabricLoader.getInstance();
        Path game = InstalledMods.gameFolder().toAbsolutePath().normalize();
        // first, because everything else adds to its hooks
        Path cache = Startup.begin(game, "Swiftboot " + version("swiftboot") + ", Fabric " + version("fabricloader") + ", Minecraft " + version("minecraft"));
        KnotLoader.classPath(EarlyStart.class.getClassLoader()).ifPresent(ModClassPath::begin);
        XaeroDownloads.begin(loader.getConfigDir());
        String mods = InstalledMods.versions();
        EarlyRequests.begin(cache.resolve("requests.txt"), mods);
        LaunchHooks.whenLoaded(EarlyRequests::finish);
        ModernFixOptions.apply(loader);
        ClassesAhead.prepare(cache, mods);
        LaunchHooks.whenLoaded(ClassesAhead::finish);
    }

    private static String version(String mod) {
        return FabricLoader.getInstance().getModContainer(mod).map(found -> found.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }

    @Override
    public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
        throw new LanguageAdapterException("Swiftboot is not a language adapter");
    }
}
