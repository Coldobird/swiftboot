package dev.swiftboot.game.mods;

import dev.swiftboot.game.reload.EpicFightHashes;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "yesman.epicfight.api.animation.types.StaticAnimation", remap = false)
abstract class EpicFightHashMixin {
    @Inject(method = "getFileHash(Lnet/minecraft/resources/ResourceLocation;)Ljava/lang/String;", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$usePrepared(ResourceLocation file, CallbackInfoReturnable<String> hash) {
        String prepared = EpicFightHashes.get(file);
        if (prepared != null) {
            hash.setReturnValue(prepared);
        }
    }
}
