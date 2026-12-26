package dev.swiftboot.game.reload.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.swiftboot.game.reload.DiagonalBlockModels;
import java.lang.ref.SoftReference;
import java.util.Collections;
import java.util.Iterator;
import java.util.Set;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puzzles Lib passes every model in the game to Diagonal Blocks, which only wants its own. */
@Pseudo
@Mixin(targets = "fuzs.puzzleslib.neoforge.impl.client.event.NeoForgeClientEventInvokers", remap = false)
abstract class PuzzlesLibModelsMixin {
    @Shadow
    private static Set<ModelResourceLocation> getTopLevelModelLocations() {
        throw new AssertionError();
    }

    // blocks and items don't change anymore, and Puzzles Lib only reads this
    @Unique
    private static SoftReference<Set<ModelResourceLocation>> swiftboot$allLocations = new SoftReference<>(null);

    @Inject(method = "getTopLevelModelLocations", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$reuseLocations(CallbackInfoReturnable<Set<ModelResourceLocation>> info) {
        Set<ModelResourceLocation> known = swiftboot$allLocations.get();
        if (known != null) {
            info.setReturnValue(known);
        }
    }

    // over a million in a big pack, so name the block states on all threads
    @Redirect(
        method = "getTopLevelModelLocations",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/core/DefaultedRegistry;iterator()Ljava/util/Iterator;", ordinal = 0))
    private static Iterator<?> swiftboot$addAllBlocks(DefaultedRegistry<?> registry, @Local Set<ModelResourceLocation> locations) {
        if (registry != BuiltInRegistries.BLOCK) {
            return registry.iterator();
        }
        locations.addAll(DiagonalBlockModels.ofAllBlocks());
        return Collections.emptyIterator();
    }

    @Inject(method = "getTopLevelModelLocations", at = @At("RETURN"))
    private static void swiftboot$keepLocations(CallbackInfoReturnable<Set<ModelResourceLocation>> info) {
        swiftboot$allLocations = new SoftReference<>(info.getReturnValue());
    }

    @Redirect(
        method = "lambda$registerLoadingHandlers$11(Lfuzs/puzzleslib/api/client/event/v1/ModelEvents$ModifyUnbakedModel;Lnet/neoforged/neoforge/client/event/ModelEvent$ModifyBakingResult;)V",
        at = @At(
            value = "INVOKE",
            target = "Lfuzs/puzzleslib/neoforge/impl/client/event/NeoForgeClientEventInvokers;getTopLevelModelLocations()Ljava/util/Set;"))
    private static Set<ModelResourceLocation> swiftboot$passChangedModels(@Coerce Object callback, ModelEvent.ModifyBakingResult event) {
        return DiagonalBlockModels.changedBy(callback).orElseGet(() -> getTopLevelModelLocations());
    }
}
