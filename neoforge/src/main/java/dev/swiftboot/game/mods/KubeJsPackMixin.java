package dev.swiftboot.game.mods;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.packs.PackType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * KubeJS collects its files on first use without a lock. Loading fails if another thread reads the unfinished map, which
 * our parallel listing of namespaces makes likely.
 */
@Pseudo
@Mixin(targets = "dev.latvian.mods.kubejs.script.data.KubeFileResourcePack", remap = false)
abstract class KubeJsPackMixin {
    @WrapMethod(method = "getGenerated")
    private Map<?, ?> swiftboot$collectOnce(Operation<Map<?, ?>> collect) {
        synchronized (this) {
            return collect.call();
        }
    }

    @WrapMethod(method = "getNamespaces")
    private Set<String> swiftboot$collectNamespacesOnce(PackType type, Operation<Set<String>> collect) {
        synchronized (this) {
            return collect.call(type);
        }
    }

    @WrapMethod(method = "close")
    private void swiftboot$closeAfterCollecting(Operation<Void> close) {
        synchronized (this) {
            close.call();
        }
    }
}
