package dev.swiftboot.game.reload.mixin;

import com.google.common.collect.ImmutableMap;
import dev.swiftboot.game.reload.StatesByModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Continuity maps every block state model to its state, but only looks up the few that are loaded. */
@Pseudo
@Mixin(targets = "me.pepperbell.continuity.client.resource.ModelWrappingHandler", remap = false)
abstract class ContinuityModelsMixin {
    @Unique
    private final StatesByModel swiftboot$states = new StatesByModel();

    @Inject(method = "createBlockStateModelIdMap", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$skipIdMap(CallbackInfoReturnable<ImmutableMap<Object, Object>> states) {
        states.setReturnValue(ImmutableMap.of());
    }

    @Redirect(
        method = "wrap",
        at = @At(value = "INVOKE", target = "Lcom/google/common/collect/ImmutableMap;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object swiftboot$findState(ImmutableMap<Object, Object> none, Object model) {
        return swiftboot$states.get((ModelResourceLocation) model);
    }
}
