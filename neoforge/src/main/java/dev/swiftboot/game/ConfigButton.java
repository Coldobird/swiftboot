package dev.swiftboot.game;

import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// separate because servers don't have these classes
final class ConfigButton {
    private ConfigButton() {
    }

    /** Adds the button in the mod list. */
    static void add(ModContainer mod) {
        mod.registerExtensionPoint(IConfigScreenFactory.class, (container, parent) -> new SettingsScreen(parent));
    }
}
