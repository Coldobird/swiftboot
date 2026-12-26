package dev.swiftboot.game.mixin;

import dev.swiftboot.game.LazyBlockCaches;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Split the Atom rebuilds the whole cache of every waterlogged state when only the fluid changed. */
@Pseudo
@Mixin(targets = "net.multyfora.sta.fluid.Brinelogging", remap = false)
public abstract class BrineloggingMixin {
    @Redirect(
        method = "refreshFluidCaches",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;initCache()V"),
        require = 0)
    private static void swiftboot$refreshFluidOnly(BlockState state) {
        LazyBlockCaches.refreshFluid(state);
    }
}
