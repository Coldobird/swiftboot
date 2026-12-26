package dev.swiftboot.game.shaders.mixin;

import dev.swiftboot.game.shaders.LastVersion;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.transform.TransformPatcher$2", remap = false)
abstract class TransformPatcherVersionMixin {
    @Redirect(
        method = "parseTranslationUnit*",
        at = @At(value = "INVOKE", target = "Ljava/util/regex/Pattern;matcher(Ljava/lang/CharSequence;)Ljava/util/regex/Matcher;"))
    private Matcher swiftboot$startAtVersion(Pattern pattern, CharSequence source) {
        return pattern.matcher(LastVersion.EXPRESSION.equals(pattern.pattern()) ? LastVersion.in(source.toString()) : source);
    }
}
