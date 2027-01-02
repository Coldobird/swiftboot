package dev.swiftboot.fabric;

import dev.swiftboot.fabric.loading.LibJfShortcut;
import dev.swiftboot.game.InstalledTargets;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

public final class ModPatches extends InstalledTargets {
    private static final Map<String, String> REQUIRED_MODS = Map.of(
        "CobblemonAnimationsMixin", "cobblemon",
        "HighlightHandlerMixin", "resourcefullib",
        "ModernFixModelsMixin", "modernfix",
        "MoreCullingModelsMixin", "moreculling",
        "MoreCullingShapesMixin", "moreculling");

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        String required = REQUIRED_MODS.get(mixin.substring(mixin.lastIndexOf('.') + 1));
        return super.shouldApplyMixin(target, mixin) && (required == null || FabricLoader.getInstance().isModLoaded(required));
    }

    /** All mixin plugins are loaded by now, so LibJF has already installed its transformer. */
    @Override
    public void acceptTargets(Set<String> ownTargets, Set<String> otherTargets) {
        LibJfShortcut.install();
    }
}
