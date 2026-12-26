package dev.swiftboot.game.startup.mixin.mods;

import dev.swiftboot.game.startup.StartupSteps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Yuushya builds a shape for every file in its jar, long before any block needs one. */
@Pseudo
@Mixin(targets = "com.yuushya.utils.AddonLoader", remap = false)
public abstract class YuushyaLoaderMixin {
    @Shadow
    public static void getCollision() {
        throw new AssertionError();
    }

    @Inject(method = "getCollision", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$readShapes(CallbackInfo callback) {
        if (StartupSteps.YUUSHYA_SHAPES.runInBackground(() -> getCollision())) {
            callback.cancel();
        }
    }
}
