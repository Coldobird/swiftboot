package dev.swiftboot.game.mods;

import dev.swiftboot.game.models.CompleteModelMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Has to apply after ModernFix, which swaps the baked models for a map that loads on demand. */
@Mixin(value = ModelBakery.class, priority = 1500)
abstract class ModernFixModelsMixin {
    @Unique
    private static final String SWIFTBOOT$DYNAMIC_MAP = "org.embeddedt.modernfix.dynamicresources.DynamicBakedModelProvider";
    @Shadow
    @Final
    private Map<ResourceLocation, UnbakedModel> topLevelModels;
    @Unique
    private Map<ResourceLocation, BakedModel> swiftboot$complete;

    // MixinExtras can't be used here, Fabric Loader only contains it since 0.15
    @Inject(method = "getBakedTopLevelModels", at = @At("RETURN"), cancellable = true)
    private synchronized void swiftboot$listAllModels(CallbackInfoReturnable<Map<ResourceLocation, BakedModel>> result) {
        Map<ResourceLocation, BakedModel> models = result.getReturnValue();
        if (!models.getClass().getName().equals(SWIFTBOOT$DYNAMIC_MAP)) {
            return;
        }
        if (swiftboot$complete == null) {
            // models without a block or item; anything loaded later has one
            Set<ResourceLocation> others = Set.copyOf(topLevelModels.keySet());
            swiftboot$complete = new CompleteModelMap<>(models, action -> {
                others.forEach(action);
                BuiltInRegistries.BLOCK.forEach(block ->
                    block.getStateDefinition().getPossibleStates().forEach(state -> action.accept(BlockModelShaper.stateToModelLocation(state))));
                BuiltInRegistries.ITEM.keySet().forEach(item -> action.accept(new ModelResourceLocation(item, "inventory")));
            });
        }
        result.setReturnValue(swiftboot$complete);
    }
}
