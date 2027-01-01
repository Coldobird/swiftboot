package dev.swiftboot.game.mods;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.swiftboot.game.models.CompleteModelMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Has to apply after ModernFix, which swaps the baked models for a map that loads on demand. */
@Mixin(value = ModelBakery.class, priority = 1500)
abstract class ModernFixModelsMixin {
    @Unique
    private static final String SWIFTBOOT$DYNAMIC_MAP = "org.embeddedt.modernfix.util.DynamicOverridableMap";
    @Shadow
    @Final
    private Map<ModelResourceLocation, UnbakedModel> topLevelModels;
    @Unique
    private Map<ModelResourceLocation, BakedModel> swiftboot$complete;

    @ModifyReturnValue(method = "getBakedTopLevelModels", at = @At("RETURN"))
    private synchronized Map<ModelResourceLocation, BakedModel> swiftboot$listAllModels(Map<ModelResourceLocation, BakedModel> models) {
        if (!models.getClass().getName().equals(SWIFTBOOT$DYNAMIC_MAP)) {
            return models;
        }
        if (swiftboot$complete == null) {
            // models without a block or item; anything loaded later has one
            Set<ModelResourceLocation> others = Set.copyOf(topLevelModels.keySet());
            swiftboot$complete = new CompleteModelMap<>(models, action -> {
                others.forEach(action);
                BuiltInRegistries.BLOCK.forEach(block ->
                    block.getStateDefinition().getPossibleStates().forEach(state -> action.accept(BlockModelShaper.stateToModelLocation(state))));
                BuiltInRegistries.ITEM.keySet().forEach(item -> action.accept(ModelResourceLocation.inventory(item)));
            });
        }
        return swiftboot$complete;
    }
}
