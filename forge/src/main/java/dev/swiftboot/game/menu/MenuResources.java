package dev.swiftboot.game.menu;

import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.server.packs.resources.PreparableReloadListener;

/** Listeners after the fonts that a menu still needs. */
final class MenuResources {
    // the name GameRenderer gives its listener
    private static final String SHADERS = "Shader Loader";

    private MenuResources() {
    }

    // Shaders of mods that draw on the title screen. Some mods also set up entity and shield renderers for their items when the first menu opens
    static boolean isNeeded(PreparableReloadListener listener) {
        return listener instanceof EntityModelSet || listener.getName().equals(SHADERS);
    }
}
