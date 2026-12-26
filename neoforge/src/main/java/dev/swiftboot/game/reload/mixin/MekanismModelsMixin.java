package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.NarrowableModels;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Mekanism runs all models through a function that only changes the ones in {@code customModels}. Some are changed in
 * place, which ModernFix wouldn't store, and the Meka-Tool would lose its glow.
 */
@Pseudo
@Mixin(targets = "mekanism.client.ClientRegistration", remap = false)
abstract class MekanismModelsMixin {
    @Shadow
    @Final
    private static Map<ResourceLocation, ?> customModels;

    @Redirect(
        method = "onModelBake(Lnet/neoforged/neoforge/client/event/ModelEvent$ModifyBakingResult;)V",
        at = @At(value = "INVOKE", target = "Ljava/util/Map;replaceAll(Ljava/util/function/BiFunction;)V"))
    private static void swiftboot$replaceCustomModels(Map<Object, Object> models, BiFunction<Object, Object, Object> replacement) {
        if (!(models instanceof NarrowableModels narrowable)) {
            models.replaceAll(replacement);
            return;
        }
        List<Object> custom = narrowable.swiftboot$withOnly(customModels::containsKey, () -> List.copyOf(models.keySet()));
        for (Object location : custom) {
            models.put(location, replacement.apply(location, models.get(location)));
        }
    }
}
