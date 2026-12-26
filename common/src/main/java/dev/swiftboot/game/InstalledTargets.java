package dev.swiftboot.game;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Skips patches for mods that aren't installed. Mixin would log a warning for each of them. */
public class InstalledTargets implements IMixinConfigPlugin {
    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        return target.startsWith("net.minecraft.")
            || InstalledTargets.class.getClassLoader().getResource(target.replace('.', '/') + ".class") != null;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> ownTargets, Set<String> otherTargets) {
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
