package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.ModelFiles;
import java.util.Map;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelManager.class)
abstract class ModelManagerMixin {
    // first step of loadBlockModels, lists the files
    @Inject(method = "lambda$loadBlockModels$7", at = @At("RETURN"))
    private static void swiftboot$cacheModelFiles(ResourceManager resources, CallbackInfoReturnable<Map<ResourceLocation, Resource>> files) {
        ModelFiles.set(files.getReturnValue());
    }

    @Inject(method = "apply", at = @At("RETURN"))
    private void swiftboot$clearModelFiles(CallbackInfo info) {
        ModelFiles.clear();
    }
}
