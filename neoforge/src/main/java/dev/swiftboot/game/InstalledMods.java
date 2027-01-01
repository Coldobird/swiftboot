package dev.swiftboot.game;

import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.Type;

public final class InstalledMods {
    /** Class name of the screen with all mods. */
    public static final String LIST_SCREEN = "net.neoforged.neoforge.client.gui.ModListScreen";
    private static final Type TITLE_SCREEN = Type.getObjectType("net/minecraft/client/gui/screens/TitleScreen");

    private InstalledMods() {
    }

    public static boolean hasErrors() {
        return ModLoader.hasErrors();
    }

    public static Path gameFolder() {
        return FMLPaths.GAMEDIR.get();
    }

    /** The Java module, each mod has its own. */
    public static String modOf(Class<?> type) {
        return String.valueOf(type.getModule().getName());
    }

    /** The mods that have their own title screen, named like in {@link #modOf}. */
    public static Set<String> withTitleScreen() {
        return ModList.get().getModFiles().stream()
            .filter(mod -> mod.getFile().getScanResult().getClasses().stream().anyMatch(type -> TITLE_SCREEN.equals(type.parent())))
            .map(mod -> mod.moduleName()).collect(Collectors.toSet());
    }

    /** Changes when any mod is added, removed, updated or replaced. */
    public static String versions() {
        return LoadingModList.get().getMods().stream()
            .map(mod -> mod.getModId() + " " + mod.getVersion() + " " + FileStates.of(mod.getOwningFile().getFile().getFilePath()))
            .sorted().collect(Collectors.joining(","));
    }
}
