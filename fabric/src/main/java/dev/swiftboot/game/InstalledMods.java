package dev.swiftboot.game;

import dev.swiftboot.fabric.loading.ClassesAhead;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.minecraft.client.gui.screens.TitleScreen;

public final class InstalledMods {
    /** Class name of the screen with all mods, from Mod Menu. */
    public static final String LIST_SCREEN = "com.terraformersmc.modmenu.gui.ModsScreen";

    private InstalledMods() {
    }

    public static Path gameFolder() {
        return FabricLoader.getInstance().getGameDir();
    }

    /** The game's constructor stops at the first error of a mod, so a menu means there was none. */
    public static boolean hasErrors() {
        return false;
    }

    /** The id of the mod a class comes from, empty for libraries of the game. */
    public static String modOf(Class<?> type) {
        CodeSource source = withoutLambda(type).getProtectionDomain().getCodeSource();
        if (type.getName().startsWith("net.minecraft.") || source == null || source.getLocation() == null) {
            return "";
        }
        try {
            return ModFiles.OWNERS.getOrDefault(Path.of(source.getLocation().toURI()).normalize(), "");
        } catch (URISyntaxException | IllegalArgumentException | FileSystemNotFoundException e) {
            return "";
        }
    }

    // the classes that Swiftboot writes for lambdas don't know which file they are from
    private static Class<?> withoutLambda(Class<?> type) {
        int lambda = type.getName().indexOf("$$Lambda");
        try {
            return lambda < 0 ? type : Class.forName(type.getName().substring(0, lambda), false, type.getClassLoader());
        } catch (ClassNotFoundException e) {
            return type;
        }
    }

    /** The mods that have their own title screen, named like in {@link #modOf}. Empty at the first start with these mods. */
    public static Set<String> withTitleScreen() {
        return ClassesAhead.directSubclasses(TitleScreen.class).map(InstalledMods::modOf).collect(Collectors.toSet());
    }

    /** Changes when any mod is added, removed, updated or replaced. */
    public static String versions() {
        Collection<ModContainer> mods = FabricLoader.getInstance().getAllMods();
        Stream<String> versions = mods.stream().map(ModContainer::getMetadata)
            .map(mod -> mod.getId() + " " + mod.getVersion().getFriendlyString()).sorted();
        // Some packs have two copies of a mod, and Fabric can take a different one each time. So look at all files, not just
        // the loaded ones.
        Stream<String> files = mods.stream().map(ModContainer::getOrigin).filter(origin -> origin.getKind() == ModOrigin.Kind.PATH)
            .flatMap(origin -> origin.getPaths().stream()).map(Path::getParent).filter(Objects::nonNull)
            .distinct().sorted().flatMap(InstalledMods::jarsIn);
        return Stream.concat(versions, files).collect(Collectors.joining(","));
    }

    private static Stream<String> jarsIn(Path folder) {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> file.toString().endsWith(".jar")).sorted()
                .map(file -> file.getFileName() + " " + FileStates.of(file)).toList().stream();
        } catch (IOException e) {
            return Stream.empty();
        }
    }

    // looked up only when the menu needs it
    private static final class ModFiles {
        static final Map<Path, String> OWNERS = new HashMap<>();

        static {
            for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
                if (mod instanceof ModContainerImpl loaded) {
                    loaded.getCodeSourcePaths().forEach(file -> OWNERS.put(file.normalize(), mod.getMetadata().getId()));
                }
            }
        }
    }
}
