package dev.swiftboot.game;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.fml.ModLoadingContext;

// separate because servers don't have these classes
final class ConfigButton {
    private static final class ForgeSettingsScreen extends SettingsScreen {
        ForgeSettingsScreen(Screen parent) {
            super(parent);
        }

        // 1.20.1 doesn't draw the background itself
        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics);
            super.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    private ConfigButton() {
    }

    /** Adds the button in the mod list. */
    static void add() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenFactory.class,
            () -> new ConfigScreenFactory((minecraft, parent) -> new ForgeSettingsScreen(parent)));
    }
}
