package dev.swiftboot.game.menu;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;

/** An invisible model for the menu while the real ones are still loading. */
public final class EmptyModel {
    private static final BakedModel MODEL = create();

    private EmptyModel() {
    }

    public static BakedModel get() {
        return MODEL;
    }

    private static BakedModel create() {
        Map<Direction, List<BakedQuad>> sides = new EnumMap<>(Direction.class);
        for (Direction side : Direction.values()) {
            sides.put(side, List.of());
        }
        return new SimpleBakedModel(List.of(), sides, false, false, false, null, ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY);
    }
}
