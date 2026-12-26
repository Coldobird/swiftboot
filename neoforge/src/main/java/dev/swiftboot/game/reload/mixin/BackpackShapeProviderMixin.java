package dev.swiftboot.game.reload.mixin;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Sophisticated Backpacks has a concurrent shape cache but only fills it from the render thread. */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedbackpacks.client.render.ClientBackpackShapeProvider", remap = false)
abstract class BackpackShapeProviderMixin {
    @Shadow
    private VoxelShape computeShapeFromLoadedModel(Minecraft minecraft, BlockState state) {
        throw new AssertionError();
    }

    @Redirect(
        method = "rebuildShapes",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/StateDefinition;getPossibleStates()Lcom/google/common/collect/ImmutableList;"))
    private ImmutableList<BlockState> swiftboot$computeInParallel(StateDefinition<Block, BlockState> definition) {
        ImmutableList<BlockState> states = definition.getPossibleStates();
        states.parallelStream().forEach(state -> computeShapeFromLoadedModel(Minecraft.getInstance(), state));
        return states;
    }
}
