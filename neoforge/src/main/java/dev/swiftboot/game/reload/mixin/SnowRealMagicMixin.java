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

/** Snow Real Magic goes over every model file, and we just listed those. */
@Pseudo
@Mixin(targets = "snownee.snow.util.ClientProxy")
abstract class SnowRealMagicMixin {
    @Redirect(
        method = "lambda$onInitializeClient$5",
        at = @At(
            value = "INVOKE",
            ordinal = 0,
            target = "Lnet/minecraft/resources/FileToIdConverter;listMatchingResources(Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;"))
    private static Map<ResourceLocation, Resource> swiftboot$reuseModelFiles(FileToIdConverter lister, ResourceManager resources) {
        return ModelFiles.list(lister, resources);
    }
}
