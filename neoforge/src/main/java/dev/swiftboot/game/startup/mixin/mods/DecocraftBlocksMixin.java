package dev.swiftboot.game.startup.mixin.mods;

import dev.swiftboot.game.startup.DecocraftModels;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.razz.decocraft.common.ModuleBlocks", remap = false)
public abstract class DecocraftBlocksMixin {
    @Shadow
    private static List<?> loadFromCentralizedRegistry() {
        throw new AssertionError();
    }

    @Shadow
    private static void loadModelsInBatches(List<?> entries) {
        throw new AssertionError();
    }

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void swiftboot$startReading(CallbackInfo callback) {
        DecocraftModels.start(() -> loadFromCentralizedRegistry(), entries -> loadModelsInBatches(entries));
    }

    @Inject(method = "loadFromCentralizedRegistry", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$useEntries(CallbackInfoReturnable<List<?>> result) {
        List<?> entries = DecocraftModels.entries();
        if (entries != null) {
            result.setReturnValue(entries);
        }
    }

    @Inject(method = "loadModelsInBatches", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$skipLoadedModels(List<?> entries, CallbackInfo callback) {
        if (DecocraftModels.areModelsLoaded(entries)) {
            callback.cancel();
        }
    }
}
