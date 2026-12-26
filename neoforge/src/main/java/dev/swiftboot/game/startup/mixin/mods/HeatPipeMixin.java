package dev.swiftboot.game.startup.mixin.mods;

import dev.swiftboot.game.startup.PipeShapes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "net.multyfora.sta.reactor.ReactorHeatPipeBlock", remap = false)
public abstract class HeatPipeMixin {
    @Unique
    private static final PipeShapes swiftboot$SHAPES = new PipeShapes("PORT");

    @Shadow
    private static VoxelShape makeShape(BlockState state) {
        throw new AssertionError();
    }

    @Redirect(
        method = "<init>",
        at = @At(
            value = "INVOKE",
            target = "Lnet/multyfora/sta/reactor/ReactorHeatPipeBlock;makeShape(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape swiftboot$shareShapes(BlockState state) {
        return swiftboot$SHAPES.get(state, 0.0, () -> makeShape(state));
    }
}
