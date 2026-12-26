package dev.swiftboot.game.mods;

import java.io.BufferedInputStream;
import java.io.InputStream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Jankson reads config files one byte at a time, unbuffered. REI's is over a megabyte. */
@Pseudo
@Mixin(
    targets = {"me.shedaniel.cloth.clothconfig.shadowed.blue.endless.jankson.Jankson", "blue.endless.jankson.Jankson"},
    remap = false)
abstract class JanksonMixin {
    // * matches all overloads, without it Mixin only looks at the first one
    @ModifyArg(method = "load*", at = @At(value = "INVOKE", target = "load"))
    private InputStream swiftboot$readInBlocks(InputStream file) {
        return new BufferedInputStream(file);
    }
}
