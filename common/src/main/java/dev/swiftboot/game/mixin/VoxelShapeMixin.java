package dev.swiftboot.game.mixin;

import dev.swiftboot.game.FastShapes;
import dev.swiftboot.game.MixinShapeFactory;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VoxelShape.class)
public abstract class VoxelShapeMixin {
    @Inject(method = "optimize", at = @At("HEAD"), cancellable = true)
    private void swiftboot$optimizeOnOneGrid(CallbackInfoReturnable<VoxelShape> result) {
        result.setReturnValue(FastShapes.optimize((VoxelShape) (Object) this, MixinShapeFactory.INSTANCE));
    }
}
