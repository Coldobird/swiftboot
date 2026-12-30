package dev.swiftboot.fabric;

import dev.swiftboot.early.NativeCode;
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
        FabricSettings settings = new FabricSettings(FabricLoader.getInstance().getConfigDir().resolve("swiftboot.properties"));
        settings.openToGame();
        if (settings.usesDll()) {
            NativeCode.beginEarly(FabricLoader.getInstance().getGameDir().resolve(".cache/swiftboot"));
        }
        ModernFixOptions.apply(FabricLoader.getInstance());
    }

    @Override
    public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
        throw new LanguageAdapterException("Swiftboot is not a language adapter");
    }
}
