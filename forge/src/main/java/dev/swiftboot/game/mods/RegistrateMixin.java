package dev.swiftboot.game.mods;

import com.google.common.collect.Multimap;
import com.google.common.collect.Multimaps;
import com.google.common.collect.Table;
import com.google.common.collect.Tables;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Create registers its items with this library. An addon can load Create's blocks on another thread meanwhile, and the
 * collections aren't thread-safe. Create can lose an item that way, such as its sandpaper.
 */
@Pseudo
@Mixin(targets = "com.tterrag.registrate.AbstractRegistrate", remap = false)
abstract class RegistrateMixin {
    @Shadow @Final @Mutable
    private Table<Object, Object, Object> registrations;
    @Shadow @Final @Mutable
    private Multimap<Object, Object> registerCallbacks;
    @Shadow @Final @Mutable
    private Multimap<Object, Object> afterRegisterCallbacks;
    @Shadow @Final @Mutable
    private Multimap<Object, Object> creativeModeTabModifiers;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void swiftboot$makeThreadSafe(CallbackInfo info) {
        registrations = Tables.synchronizedTable(registrations);
        registerCallbacks = Multimaps.synchronizedMultimap(registerCallbacks);
        afterRegisterCallbacks = Multimaps.synchronizedMultimap(afterRegisterCallbacks);
        creativeModeTabModifiers = Multimaps.synchronizedMultimap(creativeModeTabModifiers);
    }
}
