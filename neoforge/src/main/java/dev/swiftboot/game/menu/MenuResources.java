package dev.swiftboot.game.menu;

import net.minecraft.client.gui.GuiSpriteManager;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.server.packs.resources.PreparableReloadListener;

/** Listeners after the fonts that a menu still needs. */
final class MenuResources {
    // the name GameRenderer gives its listener
    private static final String SHADERS = "Shader Loader";

    private MenuResources() {
    }

    // sprites for the buttons, shaders of mods that draw on the title screen, plus the entity and shield renderers some
    // mods set up for their items when the first menu opens
    static boolean isNeeded(PreparableReloadListener listener) {
        return listener instanceof GuiSpriteManager || listener instanceof EntityModelSet || listener.getName().equals(SHADERS);
    }
}
