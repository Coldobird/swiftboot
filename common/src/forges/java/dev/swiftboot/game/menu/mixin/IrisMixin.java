package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import dev.swiftboot.game.menu.StepFrames;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Oculus creates the world shaders when the menu opens, but the menu doesn't use them. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.Iris", remap = false)
abstract class IrisMixin {
    @Shadow
    public static void onLoadingComplete() {
        throw new AssertionError();
    }

    @Shadow
    public static Optional<?> getCurrentPack() {
        throw new AssertionError();
    }

    @Inject(method = "onLoadingComplete", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$deferShaders(CallbackInfo info) {
        CompletableFuture<Void> parsed = new CompletableFuture<>();
        boolean postponed = EarlyMenu.postpone(() -> {
            // if parsing failed, Oculus tries again and reports it
            StepFrames.waitFor(parsed);
            parsed.handle((done, error) -> done).join();
            onLoadingComplete();
        });
        if (postponed) {
            info.cancel();
            parsed.completeAsync(() -> {
                swiftboot$parsePrograms();
                return null;
            }, Util.backgroundExecutor());
        }
    }

    // Oculus keeps the result. The rest has to run on the render thread.
    @Unique
    private static void swiftboot$parsePrograms() {
        getCurrentPack().ifPresent(pack -> {
            try {
                Object overworld = Class.forName("net.irisshaders.iris.shaderpack.DimensionId").getField("OVERWORLD").get(null);
                Method parse = pack.getClass().getMethod("getProgramSet", overworld.getClass());
                parse.invoke(pack, overworld);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
    }
}
