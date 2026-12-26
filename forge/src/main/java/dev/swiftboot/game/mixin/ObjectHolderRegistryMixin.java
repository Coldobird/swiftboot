package dev.swiftboot.game.mixin;

import dev.swiftboot.game.startup.HandlersByRegistry;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ObjectHolderRegistry;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only calls the object holders for the registry that was just filled. Newer Forge versions already do this. */
@Mixin(value = ObjectHolderRegistry.class, remap = false)
abstract class ObjectHolderRegistryMixin {
    @Shadow
    @Final
    @Mutable
    private static Set<Consumer<Predicate<ResourceLocation>>> objectHolders;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void swiftboot$group(CallbackInfo info) {
        objectHolders = new HandlersByRegistry();
    }

    @Redirect(
        method = "applyObjectHolders(Ljava/util/function/Predicate;)V",
        at = @At(value = "INVOKE", target = "Ljava/util/Set;forEach(Ljava/util/function/Consumer;)V"))
    private static void swiftboot$onlyMatchingRegistry(
        Set<Consumer<Predicate<ResourceLocation>>> holders,
        Consumer<? super Consumer<Predicate<ResourceLocation>>> action,
        Predicate<ResourceLocation> filter
    ) {
        if (holders instanceof HandlersByRegistry grouped) {
            grouped.forEach(filter, action);
        } else {
            holders.forEach(action);
        }
    }
}
