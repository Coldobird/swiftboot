package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.ThreadSafeFilter;
import java.util.function.Predicate;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(FileToIdConverter.class)
abstract class FileToIdConverterMixin {
    @ModifyArg(
        method = "listMatchingResources(Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/packs/resources/ResourceManager;listResources(Ljava/lang/String;Ljava/util/function/Predicate;)Ljava/util/Map;"))
    private Predicate<ResourceLocation> swiftboot$markFilter(Predicate<ResourceLocation> filter) {
        return new ThreadSafeFilter(filter);
    }

    @ModifyArg(
        method = "listMatchingResourceStacks(Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/packs/resources/ResourceManager;listResourceStacks(Ljava/lang/String;Ljava/util/function/Predicate;)Ljava/util/Map;"))
    private Predicate<ResourceLocation> swiftboot$markStackFilter(Predicate<ResourceLocation> filter) {
        return new ThreadSafeFilter(filter);
    }
}
