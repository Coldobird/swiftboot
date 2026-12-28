package dev.swiftboot.game.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyMappingLookup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Mods create their key bindings while Forge constructs them on several threads, but the maps of all bindings aren't
 * thread-safe. A mod could fail to load or lose a key. Fixed in NeoForge 1.21.1.
 */
@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
    @Unique
    private static final Object swiftboot$lock = new Object();

    @Redirect(method = "<init>*", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", remap = false))
    private Object swiftboot$addByName(Map<Object, Object> all, Object name, Object key) {
        synchronized (swiftboot$lock) {
            return all.put(name, key);
        }
    }

    @Redirect(method = "<init>*", at = @At(value = "INVOKE", target = "Lnet/minecraftforge/client/settings/KeyMappingLookup;put(Lcom/mojang/blaze3d/platform/InputConstants$Key;Lnet/minecraft/client/KeyMapping;)V", remap = false))
    private void swiftboot$addByKey(KeyMappingLookup lookup, InputConstants.Key code, KeyMapping key) {
        synchronized (swiftboot$lock) {
            lookup.put(code, key);
        }
    }

    @Redirect(method = "<init>*", at = @At(value = "INVOKE", target = "Ljava/util/Set;add(Ljava/lang/Object;)Z", remap = false))
    private boolean swiftboot$addCategory(Set<Object> categories, Object category) {
        synchronized (swiftboot$lock) {
            return categories.add(category);
        }
    }
}
