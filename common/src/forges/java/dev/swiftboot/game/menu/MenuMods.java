package dev.swiftboot.game.menu;

import dev.swiftboot.game.InstalledMods;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.packs.resources.PreparableReloadListener;

/** Mods with their own menu can need the resources they load themselves. */
final class MenuMods {
    // Other mods build their screens with owo. Connector Extras creates all of them once when the menu opens, and owo
    // shows an error over the menu if their layouts are missing. FancyMenu draws the pack's own menu.
    // Splice merges a pack's split language files. Until then the pack's menu buttons show translation keys.
    private static final Set<String> MENU_LIBRARIES = Set.of("owo", "fancymenu", "splice");

    private final Set<String> withTitleScreen = InstalledMods.modulesWithTitleScreen();
    private final Set<Module> deferred = new HashSet<>();

    boolean isNeeded(PreparableReloadListener listener) {
        String mod = listener.getClass().getModule().getName();
        return withTitleScreen.contains(mod) || MENU_LIBRARIES.contains(mod);
    }

    void addDeferred(PreparableReloadListener listener) {
        deferred.add(listener.getClass().getModule());
    }

    /** True if the mod of this screen has resources that aren't loaded yet. */
    boolean isLoading(Screen screen) {
        Module module = screen.getClass().getModule();
        return module != Screen.class.getModule() && deferred.contains(module);
    }
}
