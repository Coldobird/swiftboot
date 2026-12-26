package dev.swiftboot.game.startup.mixin;

import com.google.common.collect.ImmutableSortedMap;
import com.mojang.datafixers.util.Pair;
import dev.swiftboot.game.startup.StateCombinations;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(StateDefinition.class)
public abstract class StateDefinitionMixin {
    @Shadow
    @Final
    private ImmutableSortedMap<String, Property<?>> propertiesByName;

    // The stream is lazy, so if nothing consumes it vanilla's slow version never runs.
    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;forEach(Ljava/util/function/Consumer;)V"))
    private void swiftboot$addStates(Stream<?> lists, Consumer<List<Pair<Property<?>, Comparable<?>>>> createState) {
        StateCombinations.forEach(propertiesByName.values(), createState);
    }
}
