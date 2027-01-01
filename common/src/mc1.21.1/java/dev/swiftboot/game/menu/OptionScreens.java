package dev.swiftboot.game.menu;

import dev.swiftboot.game.InstalledMods;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;

/** Minecraft's options with all their pages, the mod list and Swiftboot's settings. Those of other mods can need anything. */
final class OptionScreens {
    private OptionScreens() {
    }

    static boolean contains(Screen screen) {
        Class<?> type = screen.getClass();
        return type == OptionsScreen.class || type == PackSelectionScreen.class || type.getName().equals(InstalledMods.LIST_SCREEN)
            || isFrom(OptionScreens.class, type) || screen instanceof OptionsSubScreen && isFrom(Screen.class, type);
    }

    private static boolean isFrom(Class<?> known, Class<?> type) {
        return InstalledMods.modOf(type).equals(InstalledMods.modOf(known));
    }
}
