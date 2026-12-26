package dev.swiftboot.game.mixin;

import dev.swiftboot.game.FastShapes;
import dev.swiftboot.game.MixinShapeFactory;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Shapes.class)
public abstract class ShapesMixin {
    @Inject(
        method = "or(Lnet/minecraft/world/phys/shapes/VoxelShape;[Lnet/minecraft/world/phys/shapes/VoxelShape;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
        at = @At("HEAD"),
        cancellable = true)
    private static void swiftboot$joinAllAtOnce(VoxelShape first, VoxelShape[] others, CallbackInfoReturnable<VoxelShape> result) {
        // vanilla returns the same instance when there are no others
        if (others.length > 0) {
            result.setReturnValue(FastShapes.or(first, others, MixinShapeFactory.INSTANCE));
        }
    }
}
