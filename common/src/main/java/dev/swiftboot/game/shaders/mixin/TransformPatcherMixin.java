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
    private static final TransformedShaders swiftboot$transformed = new TransformedShaders(
        InstalledMods.gameFolder().resolve(".cache/swiftboot/transformed-shaders.bin"), InstalledMods.versions());

    // set while Iris patches a cacheable program
    @Unique
    private static final ThreadLocal<String> swiftboot$key = new ThreadLocal<>();

    @Inject(method = "transformInternal", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$find(String name, Map<?, ?> sources, @Coerce Object parameters, CallbackInfoReturnable<Map<?, ?>> result) {
        String key = swiftboot$transformed.key(sources, parameters);
        Map<?, ?> known = key == null ? null : swiftboot$transformed.find(key, sources);
        if (known == null) {
            swiftboot$key.set(key);
        } else {
            result.setReturnValue(known);
        }
    }

    @Inject(method = "transformInternal", at = @At("RETURN"))
    private static void swiftboot$store(String name, Map<?, ?> sources, @Coerce Object parameters, CallbackInfoReturnable<Map<?, ?>> result) {
        String key = swiftboot$key.get();
        if (key != null) {
            swiftboot$key.remove();
            swiftboot$transformed.add(key, result.getReturnValue());
        }
    }
}
