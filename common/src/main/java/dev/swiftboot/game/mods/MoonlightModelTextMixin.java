package dev.swiftboot.game.mods;

import dev.swiftboot.game.startup.CompiledPatterns;
import java.util.regex.Pattern;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Moonlight rewrites model files for every wood type and recompiles the same regexes each time. */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.moonlight.api.resources.BlockTypeResTransformer", remap = false)
abstract class MoonlightModelTextMixin {
    @Redirect(
        method = "replaceFullGenericType*",
        at = @At(value = "INVOKE", target = "Ljava/util/regex/Pattern;compile(Ljava/lang/String;)Ljava/util/regex/Pattern;"))
    private static Pattern swiftboot$compileOnce(String expression) {
        return CompiledPatterns.get(expression);
    }

    @Redirect(
        method = "/^lambda\\$replaceWithTextureFromChild\\$/",
        at = @At(value = "INVOKE", target = "Ljava/lang/String;matches(Ljava/lang/String;)Z"))
    private boolean swiftboot$matchCompiled(String text, String expression) {
        return CompiledPatterns.get(expression).matcher(text).matches();
    }
}
