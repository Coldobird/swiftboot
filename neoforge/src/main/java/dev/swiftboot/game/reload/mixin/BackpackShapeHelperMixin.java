package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.HorizontalShapes;
import java.util.stream.Stream;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackShapeHelper", remap = false)
abstract class BackpackShapeHelperMixin {
    @Inject(method = "or", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$joinAllAtOnce(Stream<VoxelShape> shapes, CallbackInfoReturnable<VoxelShape> result) {
        result.setReturnValue(HorizontalShapes.union(shapes));
    }

    @Inject(method = "rotateHorizontalFromNorth", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$rotateAllAtOnce(VoxelShape shape, Direction direction, CallbackInfoReturnable<VoxelShape> result) {
        result.setReturnValue(HorizontalShapes.rotateFromNorth(shape, direction));
    }
}
