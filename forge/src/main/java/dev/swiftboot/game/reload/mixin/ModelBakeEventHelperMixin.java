package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.LazyModelLocations;
import java.util.Set;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.resources.ResourceLocation;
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
@Mixin(targets = "org.embeddedt.modernfix.forge.dynresources.ModelBakeEventHelper", remap = false)
abstract class ModelBakeEventHelperMixin {
    @Shadow
    @Final
    @Mutable
    private Set<ResourceLocation> topLevelModelLocations;

    @Redirect(method = "<init>", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, target = "topLevelModelLocations:Ljava/util/Set;"))
    private void swiftboot$listLazily(@Coerce Object helper, Set<ResourceLocation> eager) {
        topLevelModelLocations = new LazyModelLocations();
    }

    @Redirect(
        method = "lambda$new$0",
        at = @At(
            value = "INVOKE",
            target = "generateForBlock(Ljava/util/Set;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/resources/ResourceLocation;)V"))
    private void swiftboot$skipBlockStates(@Coerce Object builder, Set<ResourceLocation> locations, Block block, ResourceLocation id) {
        if (!(locations instanceof LazyModelLocations)) {
            block.getStateDefinition().getPossibleStates().forEach(state -> locations.add(BlockModelShaper.stateToModelLocation(id, state)));
        }
    }
}
