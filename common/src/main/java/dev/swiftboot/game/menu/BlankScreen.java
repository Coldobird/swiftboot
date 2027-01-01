package dev.swiftboot.game.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Open behind the loading screen while the next screen waits for the resources. */
final class BlankScreen extends Screen {
    BlankScreen() {
        super(Component.empty());
    }

    // it is never initialized, so there is nothing to rebuild
    @Override
    public void resize(Minecraft game, int width, int height) {
    }
}
