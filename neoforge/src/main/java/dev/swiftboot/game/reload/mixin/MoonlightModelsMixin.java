package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.ModelFiles;
import java.util.Map;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Moonlight searches all packs for its special models, which are in the list we just built. */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.moonlight.core.client.SpecialModelsFolder")
abstract class MoonlightModelsMixin {
    @Redirect(
        method = "scan",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/resources/FileToIdConverter;listMatchingResources(Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;"))
    private static Map<ResourceLocation, Resource> swiftboot$reuseModelFiles(FileToIdConverter lister, ResourceManager resources) {
        return ModelFiles.list(lister, resources);
    }
}
