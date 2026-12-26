package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.NamespaceListing;
import dev.swiftboot.game.reload.ThreadSafeFilter;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPackResourceManager.class)
abstract class MultiPackResourceManagerMixin {
    @Unique
    private static final String SWIFTBOOT$AFTER_PATH_CHECK =
        "Lnet/minecraft/server/packs/resources/MultiPackResourceManager;checkTrailingDirectoryPath(Ljava/lang/String;)V";

    @Shadow
    @Final
    private Map<String, FallbackResourceManager> namespacedManagers;

    @Inject(method = "listResources", at = @At(value = "INVOKE", target = SWIFTBOOT$AFTER_PATH_CHECK, shift = At.Shift.AFTER), cancellable = true)
    private void swiftboot$listInParallel(
        String path, Predicate<ResourceLocation> filter, CallbackInfoReturnable<Map<ResourceLocation, Resource>> result) {
        if (filter instanceof ThreadSafeFilter) {
            result.setReturnValue(NamespaceListing.collect(namespacedManagers.values(), manager -> manager.listResources(path, filter)));
        }
    }

    @Inject(method = "listResourceStacks", at = @At(value = "INVOKE", target = SWIFTBOOT$AFTER_PATH_CHECK, shift = At.Shift.AFTER), cancellable = true)
    private void swiftboot$listStacksInParallel(
        String path, Predicate<ResourceLocation> filter, CallbackInfoReturnable<Map<ResourceLocation, List<Resource>>> result) {
        if (filter instanceof ThreadSafeFilter) {
            result.setReturnValue(NamespaceListing.collect(namespacedManagers.values(), manager -> manager.listResourceStacks(path, filter)));
        }
    }
}
