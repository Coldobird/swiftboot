package dev.swiftboot.game.mods;

import dev.swiftboot.game.reload.EpicFightHashes;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Epic Fight hashes all its animation files on the render thread, which takes many seconds. */
@Pseudo
@Mixin(targets = "yesman.epicfight.api.animation.AnimationManager", remap = false)
abstract class EpicFightAnimationsMixin {
    @Inject(method = "prepare(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)Ljava/util/List;", at = @At("RETURN"))
    private void swiftboot$hashFiles(ResourceManager resources, ProfilerFiller profiler, CallbackInfoReturnable<List<ResourceLocation>> animations) {
        EpicFightHashes.prepare(animations.getReturnValue());
    }

    @Inject(method = "apply(Ljava/util/List;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("RETURN"))
    private void swiftboot$forgetHashes(List<ResourceLocation> animations, ResourceManager resources, ProfilerFiller profiler, CallbackInfo apply) {
        EpicFightHashes.clear();
    }
}
