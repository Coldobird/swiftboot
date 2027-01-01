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
    // Mixin's name for a mod's anonymous class inside the game's own. It doesn't show which mod it is from, and older
    // versions of FancyMenu load the menu's pictures in one.
    private static final String INJECTED = "$Anonymous$";
    // Xaero's update notice, it opens over the menu and only has text, buttons and pictures it loads itself
    private static final Set<String> READY_SCREENS = Set.of("xaero.common.gui.GuiWidgetUpdateAll");

    private final Set<String> withTitleScreen = InstalledMods.withTitleScreen();
    private final Set<String> deferred = new HashSet<>();

    boolean isNeeded(PreparableReloadListener listener) {
        String mod = InstalledMods.modOf(listener.getClass());
        return withTitleScreen.contains(mod) || MENU_LIBRARIES.contains(mod) || listener.getClass().getName().contains(INJECTED);
    }

    void addDeferred(PreparableReloadListener listener) {
        deferred.add(InstalledMods.modOf(listener.getClass()));
    }

    /** True if the mod of this screen has resources that aren't loaded yet. */
    boolean isLoading(Screen screen) {
        if (READY_SCREENS.contains(screen.getClass().getName())) {
            return false;
        }
        String mod = InstalledMods.modOf(screen.getClass());
        return !mod.equals(InstalledMods.modOf(Screen.class)) && deferred.contains(mod);
    }
}
