package dev.swiftboot.game.reload.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.swiftboot.game.reload.LazyModelLocations;
import dev.swiftboot.game.reload.ModelFiles;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.Block;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/** ModernFix builds the location of every block state twice per reload. Almost no mod asks for them. */
@Pseudo
@Mixin(
    targets = {
        "org.embeddedt.modernfix.forge.dynresources.ModelBakeEventHelper_NeoForge",
        // before ModernFix 5.29
        "org.embeddedt.modernfix.neoforge.dynresources.ModelBakeEventHelper"},
    remap = false)
abstract class ModelBakeEventHelperMixin {
    @Shadow
    @Final
    @Mutable
    private Set<ModelResourceLocation> topLevelModelLocations;

    @Redirect(
        method = "<init>",
        at = @At(
            value = "FIELD",
            opcode = Opcodes.PUTFIELD,
            target = "topLevelModelLocations:Ljava/util/Set;"))
    private void swiftboot$listLazily(@Coerce Object helper, Set<ModelResourceLocation> eager) {
        topLevelModelLocations = new LazyModelLocations();
    }

    @WrapWithCondition(
        method = "lambda$new$0",
        at = @At(
            value = "INVOKE",
            target = "generateForBlock(Ljava/util/Set;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/resources/ResourceLocation;)V"))
    private boolean swiftboot$skipBlockStates(@Coerce Object builder, Set<ModelResourceLocation> locations, Block block, ResourceLocation id) {
        return !(locations instanceof LazyModelLocations);
    }

    @Redirect(
        method = "<init>",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/resources/FileToIdConverter;listMatchingResources(Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;"))
    private Map<ResourceLocation, Resource> swiftboot$reuseModelFiles(FileToIdConverter lister, ResourceManager resources) {
        return ModelFiles.list(lister, resources);
    }
}
