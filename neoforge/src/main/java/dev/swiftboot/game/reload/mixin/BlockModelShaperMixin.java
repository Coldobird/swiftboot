package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.ModernFixModelCache;
import java.util.Collections;
import java.util.Iterator;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Applies after ModernFix, which loops over all block states on the render thread. Mixin renames the method ModernFix
 * adds, so match it by descriptor.
 */
@Mixin(value = BlockModelShaper.class, priority = 1500)
abstract class BlockModelShaperMixin {
    @Dynamic("Added by ModernFix's dynamic_resources")
    @Redirect(
        method = "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/core/DefaultedRegistry;iterator()Ljava/util/Iterator;"))
    private Iterator<Block> swiftboot$clearInParallel(DefaultedRegistry<Block> blocks) {
        ModernFixModelCache.clearAll();
        return Collections.emptyIterator();
    }
}
