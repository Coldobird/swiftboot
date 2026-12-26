package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.LazyModelLocations;
import dev.swiftboot.game.reload.NarrowableModels;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(
    targets = {
        "org.embeddedt.modernfix.forge.dynresources.ModelBakeEventHelper_NeoForge$EmulatedModelRegistry",
        // before ModernFix 5.29
        "org.embeddedt.modernfix.neoforge.dynresources.ModelBakeEventHelper$EmulatedModelRegistry"},
    remap = false)
abstract class EmulatedModelRegistryMixin implements NarrowableModels {
    @Shadow
    @Final
    @Mutable
    private Set<ModelResourceLocation> ourModelLocations;

    @Override
    public <T> T swiftboot$withOnly(Predicate<ResourceLocation> ids, Supplier<T> action) {
        Set<ModelResourceLocation> all = ourModelLocations;
        if (!(all instanceof LazyModelLocations locations)) {
            return action.get();
        }
        ourModelLocations = locations.only(ids);
        try {
            return action.get();
        } finally {
            ourModelLocations = all;
        }
    }
}
