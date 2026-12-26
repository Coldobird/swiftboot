package dev.swiftboot.game;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.Type;

public final class InstalledMods {
    private static final Type TITLE_SCREEN = Type.getObjectType("net/minecraft/client/gui/screens/TitleScreen");

    private InstalledMods() {
    }

    public static boolean hasErrors() {
        return !ModLoader.isLoadingStateValid();
    }

    public static Path gameFolder() {
        return FMLPaths.GAMEDIR.get();
    }

    /** Names of the Java modules of mods that have their own title screen. */
    public static Set<String> modulesWithTitleScreen() {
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

    public static Optional<String> files() throws IOException {
        List<String> files = new ArrayList<>();
        for (var mod : LoadingModList.get().getModFiles()) {
            Path file = mod.getFile().getFilePath();
            if (file.getFileSystem() != FileSystems.getDefault()) {
                // inside another mod's jar
                continue;
            }
            BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
            if (!attributes.isRegularFile()) {
                return Optional.empty();
            }
            files.add(file + "|" + attributes.size() + "|" + attributes.lastModifiedTime().toMillis());
        }
        files.sort(null);
        return Optional.of(String.join("\n", files));
    }
}
