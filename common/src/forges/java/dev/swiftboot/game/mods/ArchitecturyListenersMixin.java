package dev.swiftboot.game.mods;

import com.google.common.collect.Multimap;
import com.google.common.collect.Multimaps;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mods wait here for single entries, on the same threads as in {@link ArchitecturyEntriesMixin}. */
@Pseudo
@Mixin(targets = "dev.architectury.registry.registries.forge.RegistrarManagerImpl", remap = false)
abstract class ArchitecturyListenersMixin {
    @Shadow @Final @Mutable
    private static Multimap<Object, Object> LISTENERS;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void swiftboot$makeThreadSafe(CallbackInfo info) {
        LISTENERS = Multimaps.synchronizedMultimap(LISTENERS);
    }
}
