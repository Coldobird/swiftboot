package dev.swiftboot.game.mods;

import com.google.gson.Gson;
import dev.swiftboot.game.ParallelResults;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Cobblemon parses 1000+ animation files one by one on the render thread. Parsing only needs the file and the
 * particle effects (already loaded by then), so it can run in parallel. Registration and error reporting stay on the
 * render thread.
 */
@Pseudo
@Mixin(targets = "com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockAnimationRepository")
abstract class CobblemonAnimationsMixin {
    @Unique
    private static final String SWIFTBOOT$GROUP = "com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockAnimationGroup";
    @Shadow(remap = false)
    @Final
    private static Gson gson;
    @Unique
    private ParallelResults<Resource, Object> swiftboot$groups;
    @Unique
    private Resource swiftboot$opened;

    @Redirect(
        method = "loadAnimations",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/packs/resources/ResourceManager;listResources(Ljava/lang/String;Ljava/util/function/Predicate;)Ljava/util/Map;"))
    private Map<ResourceLocation, Resource> swiftboot$parseInParallel(ResourceManager resources, String folder, Predicate<ResourceLocation> filter)
        throws ClassNotFoundException {
        Map<ResourceLocation, Resource> files = resources.listResources(folder, filter);
        Class<?> group = Class.forName(SWIFTBOOT$GROUP, true, getClass().getClassLoader());
        swiftboot$groups = new ParallelResults<>(files.values(), file -> {
            try (Reader reader = new InputStreamReader(file.open(), StandardCharsets.UTF_8)) {
                return gson.fromJson(reader, group);
            }
        });
        return files;
    }

    @Redirect(
        method = "loadAnimations",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/Resource;open()Ljava/io/InputStream;"))
    private InputStream swiftboot$skipOpening(Resource file) throws IOException {
        swiftboot$opened = swiftboot$groups != null && swiftboot$groups.contains(file) ? file : null;
        return swiftboot$opened == null ? file.open() : InputStream.nullInputStream();
    }

    @Redirect(
        method = "loadAnimations",
        at = @At(value = "INVOKE", remap = false, target = "Lcom/google/gson/Gson;fromJson(Ljava/io/Reader;Ljava/lang/Class;)Ljava/lang/Object;"))
    private Object swiftboot$takeParsed(Gson parser, Reader reader, Class<?> type) throws Exception {
        Resource file = swiftboot$opened;
        swiftboot$opened = null;
        return file == null ? parser.fromJson(reader, type) : swiftboot$groups.take(file);
    }
}
