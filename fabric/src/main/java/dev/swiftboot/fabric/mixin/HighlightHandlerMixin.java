package dev.swiftboot.fabric.mixin;

import com.google.gson.JsonElement;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Builds Resourceful Lib's block highlights on the loading thread. If a world is loaded they're in use, so wait for
 * it.
 * Method names are the ones in the mod's jar, since it overrides Minecraft methods with different parameter types.
 */
@Pseudo
@Mixin(targets = "com.teamresourceful.resourcefullib.client.highlights.HighlightHandler", remap = false)
abstract class HighlightHandlerMixin {
    @Unique
    private volatile Object swiftboot$applied;

    @Shadow(remap = false)
    protected abstract void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler);

    @SuppressWarnings("unchecked")
    @Inject(
        method = "method_18789(Lnet/minecraft/class_3300;Lnet/minecraft/class_3695;)Ljava/lang/Object;",
        at = @At("RETURN"))
    private void swiftboot$applyEarly(ResourceManager resources, ProfilerFiller profiler, CallbackInfoReturnable<Object> files) {
        swiftboot$applied = null;
        if (Minecraft.getInstance().level == null) {
            apply((Map<ResourceLocation, JsonElement>) files.getReturnValue(), resources, profiler);
            swiftboot$applied = files.getReturnValue();
        }
    }

    @Inject(
        method = "apply(Ljava/util/Map;Lnet/minecraft/class_3300;Lnet/minecraft/class_3695;)V",
        at = @At("HEAD"),
        cancellable = true)
    private void swiftboot$skipIfApplied(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler, CallbackInfo info) {
        if (files == swiftboot$applied) {
            swiftboot$applied = null;
            info.cancel();
        }
    }
}
