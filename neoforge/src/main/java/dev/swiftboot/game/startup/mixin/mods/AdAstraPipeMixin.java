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
@Mixin(targets = "earth.terrarium.adastra.common.blocks.pipes.PipeBlock", remap = false)
public abstract class AdAstraPipeMixin {
    @Unique
    private static final PipeShapes swiftboot$SHAPES = new PipeShapes(null);

    @Shadow
    public static VoxelShape makeShape(BlockState state, double size) {
        throw new AssertionError();
    }

    @Redirect(
        method = "lambda$new$2",
        at = @At(
            value = "INVOKE",
            target = "Learth/terrarium/adastra/common/blocks/pipes/PipeBlock;makeShape(Lnet/minecraft/world/level/block/state/BlockState;D)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape swiftboot$shareShapes(BlockState state, double size) {
        return swiftboot$SHAPES.get(state, size, () -> makeShape(state, size));
    }
}
