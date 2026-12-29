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
 * Applied Energistics and its addons fill this map while mods are loaded on several threads, and it isn't thread-safe. If
 * a menu gets lost, the game fails to start.
 */
@Pseudo
@Mixin(targets = "appeng.init.InitMenuTypes", remap = false)
abstract class Ae2MenuTypesMixin {
    @Shadow @Final @Mutable
    private static Map<Object, Object> REGISTRATION_QUEUE;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void swiftboot$makeThreadSafe(CallbackInfo info) {
        REGISTRATION_QUEUE = Collections.synchronizedMap(REGISTRATION_QUEUE);
    }
}
