package dev.swiftboot.game.shaders.mixin;

import dev.swiftboot.game.InstalledMods;
import dev.swiftboot.game.shaders.PreprocessedShaders;
import dev.swiftboot.game.shaders.PreprocessorRun;
import org.anarres.cpp.Preprocessor;
import org.anarres.cpp.Token;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor", remap = false)
abstract class JcppProcessorMixin {
    @Unique
    private static final PreprocessedShaders swiftboot$cache = new PreprocessedShaders(
        InstalledMods.gameFolder().resolve(".cache/swiftboot/shaders.bin"), InstalledMods.versions());

    @Unique
    private static final ThreadLocal<PreprocessorRun> swiftboot$current = new ThreadLocal<>();

    @Inject(method = "glslPreprocessSource", at = @At("HEAD"))
    private static void swiftboot$begin(String source, Iterable<?> macros, CallbackInfoReturnable<String> result) {
        swiftboot$current.set(new PreprocessorRun(swiftboot$cache, source, macros));
    }

    // Everything around the preprocessor still runs, since mods like Iris Additions modify its output.
    @Redirect(method = "glslPreprocessSource", at = @At(value = "INVOKE", target = "Lorg/anarres/cpp/Preprocessor;token()Lorg/anarres/cpp/Token;"))
    private static Token swiftboot$next(Preprocessor preprocessor) throws Exception {
        return swiftboot$current.get().next(preprocessor);
    }

    @Inject(method = "glslPreprocessSource", at = @At("RETURN"))
    private static void swiftboot$end(String source, Iterable<?> macros, CallbackInfoReturnable<String> result) {
        swiftboot$current.remove();
    }
}
