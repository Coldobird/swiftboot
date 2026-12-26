package dev.swiftboot.game.shaders.mixin;

import dev.swiftboot.game.InstalledMods;
import dev.swiftboot.game.shaders.TransformedShaders;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.transform.TransformPatcher", remap = false)
abstract class TransformPatcherMixin {
    @Unique
    private static final TransformedShaders SWIFTBOOT$TRANSFORMED = new TransformedShaders(
        InstalledMods.gameFolder().resolve(".cache/swiftboot/transformed-shaders.bin"), InstalledMods.versions());

    // set while Iris patches a cacheable program
    @Unique
    private static final ThreadLocal<String> SWIFTBOOT$KEY = new ThreadLocal<>();

    @Inject(method = "transformInternal", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$find(String name, Map<?, ?> sources, @Coerce Object parameters, CallbackInfoReturnable<Map<?, ?>> result) {
        String key = SWIFTBOOT$TRANSFORMED.key(sources, parameters);
        Map<?, ?> known = key == null ? null : SWIFTBOOT$TRANSFORMED.find(key, sources);
        if (known == null) {
            SWIFTBOOT$KEY.set(key);
        } else {
            result.setReturnValue(known);
        }
    }

    @Inject(method = "transformInternal", at = @At("RETURN"))
    private static void swiftboot$store(String name, Map<?, ?> sources, @Coerce Object parameters, CallbackInfoReturnable<Map<?, ?>> result) {
        String key = SWIFTBOOT$KEY.get();
        if (key != null) {
            SWIFTBOOT$KEY.remove();
            SWIFTBOOT$TRANSFORMED.add(key, result.getReturnValue());
        }
    }
}
