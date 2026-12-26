package dev.swiftboot.fabric;

import dev.swiftboot.fabric.loading.LibJfShortcut;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class ModPatches implements IMixinConfigPlugin {
    private static final Map<String, String> REQUIRED_MODS = Map.of(
        "CobblemonAnimationsMixin", "cobblemon",
        "HighlightHandlerMixin", "resourcefullib",
        "ModernFixModelsMixin", "modernfix",
        "MoreCullingShapesMixin", "moreculling");

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        String required = REQUIRED_MODS.get(mixin.substring(mixin.lastIndexOf('.') + 1));
        return required == null || FabricLoader.getInstance().isModLoaded(required);
    }

    /** All mixin plugins are loaded by now, so LibJF has already installed its transformer. */
    @Override
    public void acceptTargets(Set<String> ownTargets, Set<String> otherTargets) {
        LibJfShortcut.install();
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode targetClass, String mixin, IMixinInfo info) {
    }

    @Override
    public void postApply(String target, ClassNode targetClass, String mixin, IMixinInfo info) {
    }
}
