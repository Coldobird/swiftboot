package dev.swiftboot.game.mods;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** TaCZ sets up two new JSON readers for every cube of every gun model. That takes longer than reading the cube. */
@Pseudo
@Mixin(targets = "com.tacz.guns.client.resource.pojo.model.CubesItem$Deserializer", remap = false)
abstract class TaczCubesMixin {
    @Unique
    private static final Gson SWIFTBOOT$CUBES = new GsonBuilder().excludeFieldsWithoutExposeAnnotation().create();
    @Unique
    private static final Gson SWIFTBOOT$FACES = new Gson();

    @Redirect(method = "deserialize*", at = @At(value = "INVOKE", target = "Lcom/google/gson/GsonBuilder;create()Lcom/google/gson/Gson;"))
    private Gson swiftboot$reuseCubes(GsonBuilder settings) {
        return SWIFTBOOT$CUBES;
    }

    @Redirect(method = "deserialize*", at = @At(value = "NEW", target = "()Lcom/google/gson/Gson;"))
    private Gson swiftboot$reuseFaces() {
        return SWIFTBOOT$FACES;
    }
}
