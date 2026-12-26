package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.NarrowableModels;
import java.util.Map;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Alex's Mobs loops over all models to find one item. */
@Pseudo
@Mixin(targets = "com.github.alexthe666.alexsmobs.ClientProxy", remap = false)
abstract class AlexsMobsModelsMixin {
    @Redirect(method = "onBakingCompleted", at = @At(value = "INVOKE", target = "Ljava/util/Map;entrySet()Ljava/util/Set;"))
    private static Set<Map.Entry<Object, Object>> swiftboot$listPickaxe(Map<Object, Object> models) {
        return NarrowableModels.withOnly(models, id -> id.toString().contains("alexsmobs:ghostly_pickaxe"), models::entrySet);
    }
}
