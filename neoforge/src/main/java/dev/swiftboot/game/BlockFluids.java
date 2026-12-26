package dev.swiftboot.game;

import dev.swiftboot.game.mixin.BlockBehaviourInvoker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

final class BlockFluids {
    private BlockFluids() {
    }

    /** Skips the fluid cached in the state and asks the block. */
    static FluidState of(BlockState state) {
        return ((BlockBehaviourInvoker) state.getBlock()).swiftboot$getFluidState(state);
    }
}
