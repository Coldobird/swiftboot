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

/** The registries that {@link ArchitecturyEntriesMixin} is about, filled by the same threads. */
@Pseudo
@Mixin(targets = "dev.architectury.registry.registries.forge.RegistrarManagerImpl$RegistryProviderImpl", remap = false)
abstract class ArchitecturyRegistriesMixin {
    @Shadow @Final @Mutable
    private static Map<Object, Object> CUSTOM_REGS;
    @Shadow @Final @Mutable
    private Map<Object, Object> registry;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void swiftboot$makeCustomThreadSafe(CallbackInfo info) {
        CUSTOM_REGS = Collections.synchronizedMap(CUSTOM_REGS);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void swiftboot$makeThreadSafe(CallbackInfo info) {
        registry = Collections.synchronizedMap(registry);
    }
}
