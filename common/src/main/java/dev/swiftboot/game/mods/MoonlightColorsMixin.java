package dev.swiftboot.game.mods;

import java.util.List;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Moonlight tries every color on the name of every block and item, and builds four new texts for each. Most names have
 * no color, so look for one first.
 */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.moonlight.core.set.BlocksColorInternal", remap = false)
abstract class MoonlightColorsMixin {
    @Redirect(
        method = {"scanRegistryAndDetectSets", "addColoredFromRegistry"},
        at = @At(value = "INVOKE", target = "Ljava/lang/String;contains(Ljava/lang/CharSequence;)Z"))
    private static boolean swiftboot$mayHaveColor(String name, CharSequence separator, Map<?, ?> colors, List<String> colorNames) {
        if (name.contains(separator)) {
            for (String color : colorNames) {
                if (name.startsWith(color) || name.endsWith(color)) {
                    return true;
                }
            }
        }
        return false;
    }
}
