package dev.swiftboot.game.mods;

import java.util.Collections;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Filled together with the map in {@link Ae2MenuTypesMixin}, from the same threads. A lost entry is a menu that doesn't
 * open.
 */
@Pseudo
@Mixin(targets = "appeng.menu.MenuOpener", remap = false)
abstract class Ae2MenuOpenersMixin {
    @Shadow @Final @Mutable
    private static Map<Object, Object> registry;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void swiftboot$makeThreadSafe(CallbackInfo info) {
        registry = Collections.synchronizedMap(registry);
    }
}
