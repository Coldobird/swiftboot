package dev.swiftboot.game.menu;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.neoforged.neoforge.client.gui.ModListScreen;

/** Minecraft's options with all their pages and the mod list. Those of mods can need anything. */
final class OptionScreens {
    private OptionScreens() {
    }

    static boolean contains(Screen screen) {
        return screen.getClass() == OptionsScreen.class || screen.getClass() == PackSelectionScreen.class || screen.getClass() == ModListScreen.class
            || screen instanceof OptionsSubScreen && screen.getClass().getModule() == Screen.class.getModule();
    }
}
