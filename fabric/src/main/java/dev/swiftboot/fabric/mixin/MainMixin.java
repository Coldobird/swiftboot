package dev.swiftboot.fabric.mixin;

import dev.swiftboot.early.LaunchHooks;
import dev.swiftboot.fabric.loading.ClassesAhead;
import net.minecraft.client.main.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Main.class)
abstract class MainMixin {
    @Inject(method = "main", at = @At("HEAD"), remap = false)
    private static void swiftboot$gameStarts(CallbackInfo callback) {
        LaunchHooks.gameStarts();
        ClassesAhead.begin();
    }
}
