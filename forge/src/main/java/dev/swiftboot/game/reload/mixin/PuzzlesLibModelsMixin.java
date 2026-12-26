package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.DiagonalBlockModels;
import java.util.function.Supplier;
import net.minecraftforge.client.event.ModelEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Puzzles Lib passes every model in the game to Diagonal Blocks, which only wants its own. */
@Pseudo
@Mixin(targets = "fuzs.puzzleslib.impl.client.event.ForgeClientEventInvokers", remap = false)
abstract class PuzzlesLibModelsMixin {
    @Redirect(
        method = "lambda$registerLoadingHandlers$6(Lfuzs/puzzleslib/api/client/event/v1/ModelEvents$ModifyUnbakedModel;Lnet/minecraftforge/client/event/ModelEvent$ModifyBakingResult;)V",
        at = @At(value = "INVOKE", target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;"))
    private static Object swiftboot$passChangedModels(Supplier<?> all, @Coerce Object callback, ModelEvent.ModifyBakingResult event) {
        return DiagonalBlockModels.changedBy(callback).<Object>map(changed -> changed).orElseGet(all);
    }
}
