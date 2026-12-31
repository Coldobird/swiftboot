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
 * What mods add to one registry. Addons add theirs to the registry of the mod they extend while mods are loaded on several
 * threads, and the map isn't thread-safe. If an entry gets lost, the game fails to start.
 */
@Pseudo
@Mixin(targets = "dev.architectury.registry.registries.forge.RegistrarManagerImpl$Data", remap = false)
abstract class ArchitecturyEntriesMixin {
    @Shadow @Final @Mutable
    private Map<Object, Object> objects;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void swiftboot$makeThreadSafe(CallbackInfo info) {
        objects = Collections.synchronizedMap(objects);
    }
}
