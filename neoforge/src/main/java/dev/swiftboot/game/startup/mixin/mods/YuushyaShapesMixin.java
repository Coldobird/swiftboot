package dev.swiftboot.game.startup.mixin.mods;

import dev.swiftboot.game.startup.StartupSteps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.yuushya.collision.CollisionFileReader", remap = false)
public abstract class YuushyaShapesMixin {
    @Inject(method = "getCollisionMap", at = @At("HEAD"))
    private static void swiftboot$awaitShapes(CallbackInfoReturnable<?> result) {
        StartupSteps.YUUSHYA_SHAPES.await();
    }

    @Inject(method = "setCollisionMap", at = @At("HEAD"))
    private static void swiftboot$awaitShapes(CallbackInfo callback) {
        StartupSteps.YUUSHYA_SHAPES.await();
    }
}
