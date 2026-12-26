package dev.swiftboot.game;

import java.nio.file.Path;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.ModOrigin;

public final class InstalledMods {
    private InstalledMods() {
    }

    public static Path gameFolder() {
        return FabricLoader.getInstance().getGameDir();
    }

    /** Changes when any mod is added, removed, updated or replaced. */
    public static String versions() {
        return FabricLoader.getInstance().getAllMods().stream().map(InstalledMods::version).sorted().collect(Collectors.joining(","));
    }

    private static String version(ModContainer mod) {
        ModMetadata metadata = mod.getMetadata();
        return metadata.getId() + " " + metadata.getVersion().getFriendlyString() + " " + fileStates(mod);
    }

    private static String fileStates(ModContainer mod) {
        ModOrigin origin = mod.getOrigin();
        return origin.getKind() != ModOrigin.Kind.PATH ? "" : origin.getPaths().stream().map(FileStates::of).collect(Collectors.joining(" "));
    }
}
