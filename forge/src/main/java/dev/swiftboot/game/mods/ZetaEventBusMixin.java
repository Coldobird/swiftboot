package dev.swiftboot.game.mods;

import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Zeta, Quark's library, fills a map that isn't thread-safe while mods are constructed on several threads. Quark could
 * fail to load or hang.
 */
@Pseudo
@Mixin(targets = "org.violetmoon.zetaimplforge.event.ForgeZetaEventBus", remap = false)
abstract class ZetaEventBusMixin {
    @Redirect(method = "subscribeMethod", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object swiftboot$addListener(Map<Object, Object> listeners, Object method, Object listener) {
        synchronized (listeners) {
            return listeners.put(method, listener);
        }
    }

    @Redirect(method = "unsubscribeMethod", at = @At(value = "INVOKE", target = "Ljava/util/Map;remove(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object swiftboot$removeListener(Map<Object, Object> listeners, Object method) {
        synchronized (listeners) {
            return listeners.remove(method);
        }
    }
}
