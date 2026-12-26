package dev.swiftboot.game.reload;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;

/**
 * Parses a known set of models on several threads. With ModernFix they'd be parsed one at a time when the bakery
 * needs them.
 */
public final class ParsedModels {
    private final Map<ResourceLocation, BlockModel> byFile = new ConcurrentHashMap<>();

    public ParsedModels(Collection<ModelResourceLocation> locations, Map<ResourceLocation, BlockModel> source) {
        locations.parallelStream().map(location -> ModelBakery.MODEL_LISTER.idToFile(location.id())).distinct().forEach(file -> parse(file, source));
    }

    private void parse(ResourceLocation file, Map<ResourceLocation, BlockModel> source) {
        try {
            BlockModel model = source.get(file);
            if (model != null) {
                byFile.put(file, model);
            }
        } catch (RuntimeException e) {
            // the bakery reads it again and reports the error
        }
    }

    /** Each model is only returned once because the bakery modifies it. */
    public BlockModel take(ResourceLocation file) {
        return byFile.remove(file);
    }
}
