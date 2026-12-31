package dev.swiftboot.fabric;

import dev.swiftboot.agent.Log;
import dev.swiftboot.early.NativeCode;
import dev.swiftboot.early.StartLog;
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
        StartLog log = StartLog.begin(FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize(),
            "Swiftboot " + version("swiftboot") + ", Fabric " + version("fabricloader") + ", Minecraft " + version("minecraft"));
        FabricSettings settings = new FabricSettings(FabricLoader.getInstance().getConfigDir().resolve("swiftboot.properties"));
        settings.openToGame();
        Log.write("Settings: " + settings.describe());
        if (settings.usesDll()) {
            NativeCode.beginEarly(FabricLoader.getInstance().getGameDir().resolve(".cache/swiftboot"));
        }
        log.describeWindows();
        log.whenMenuShows(log::finish);
        ModernFixOptions.apply(FabricLoader.getInstance());
    }

    private static String version(String mod) {
        return FabricLoader.getInstance().getModContainer(mod).map(found -> found.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }

    @Override
    public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
        throw new LanguageAdapterException("Swiftboot is not a language adapter");
    }
}
