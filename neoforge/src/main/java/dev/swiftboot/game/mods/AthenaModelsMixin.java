package dev.swiftboot.game.mods;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Athena looks through a block's files for each of its model types, and again for every state. Almost no block has an
 * Athena model, so remember the ones that don't.
 */
@Pseudo
@Mixin(targets = "earth.terrarium.athena.impl.loading.AthenaResourceLoader", remap = false)
abstract class AthenaModelsMixin {
    @Unique
    private static final String SWIFTBOOT$TYPE = "athena:loader";
    @Unique
    private static final Set<ResourceLocation> SWIFTBOOT$NO_MODEL = ConcurrentHashMap.newKeySet();
    @Shadow
    private static Function<ResourceLocation, List<BlockStateModelLoader.LoadedJson>> getter;
    @Shadow
    @Final
    private static Map<ResourceLocation, JsonElement> data;

    @Inject(method = {"setGetter", "reload"}, at = {@At("HEAD"), @At("RETURN")})
    private static void swiftboot$clearCache(CallbackInfo info) {
        SWIFTBOOT$NO_MODEL.clear();
    }

    @Inject(method = "getData", at = @At("HEAD"), cancellable = true)
    private static void swiftboot$skipMissingModel(ResourceLocation type, ResourceLocation block, CallbackInfoReturnable<JsonObject> found) {
        if (SWIFTBOOT$NO_MODEL.contains(block)) {
            found.setReturnValue(null);
        }
    }

    @Inject(method = "getData", at = @At("RETURN"))
    private static void swiftboot$cacheMissingModel(ResourceLocation type, ResourceLocation block, CallbackInfoReturnable<JsonObject> found) {
        if (found.getReturnValue() == null && !SWIFTBOOT$NO_MODEL.contains(block) && !swiftboot$hasModel(block)) {
            SWIFTBOOT$NO_MODEL.add(block);
        }
    }

    @Unique
    private static boolean swiftboot$hasModel(ResourceLocation block) {
        JsonElement own = data.get(block);
        if (own != null) {
            return swiftboot$hasType(own);
        }
        List<BlockStateModelLoader.LoadedJson> files = getter.apply(block.withPath(path -> "blockstates/" + path + ".json"));
        return files != null && files.stream().anyMatch(file -> swiftboot$hasType(file.data()));
    }

    @Unique
    private static boolean swiftboot$hasType(JsonElement model) {
        return model instanceof JsonObject object && object.has(SWIFTBOOT$TYPE);
    }
}
