package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.ParsedModels;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.ClientHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelBakery.class)
abstract class ModelBakeryMixin {
    @Shadow
    @Final
    private Map<ResourceLocation, BlockModel> modelResources;
    @Unique
    private UnbakedModel swiftboot$lastRegistered;
    @Unique
    private ParsedModels swiftboot$parsed;

    @Redirect(
        method = "<init>",
        at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/ClientHooks;onRegisterAdditionalModels(Ljava/util/Set;)V"))
    private void swiftboot$parseAdditionalModels(Set<ModelResourceLocation> models) {
        ClientHooks.onRegisterAdditionalModels(models);
        swiftboot$parsed = new ParsedModels(models, modelResources);
    }

    @Redirect(method = "loadBlockModel", at = @At(value = "INVOKE", ordinal = 1, target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object swiftboot$takeParsed(Map<ResourceLocation, BlockModel> models, Object file) {
        BlockModel parsed = swiftboot$parsed == null ? null : swiftboot$parsed.take((ResourceLocation) file);
        return parsed == null ? models.get(file) : parsed;
    }

    @Inject(method = "bakeModels", at = @At("HEAD"))
    private void swiftboot$clearParsed(CallbackInfo info) {
        swiftboot$parsed = null;
    }

    /** Thousands of states in a row can share one model, and its dependencies are already loaded after the first. */
    @Redirect(
        method = "registerModelAndLoadDependencies",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/model/UnbakedModel;getDependencies()Ljava/util/Collection;"))
    private Collection<ResourceLocation> swiftboot$loadDependenciesOnce(UnbakedModel model) {
        if (model == swiftboot$lastRegistered) {
            return List.of();
        }
        swiftboot$lastRegistered = model;
        return model.getDependencies();
    }
}
