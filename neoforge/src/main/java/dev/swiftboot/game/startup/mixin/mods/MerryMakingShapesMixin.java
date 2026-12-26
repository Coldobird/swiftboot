package dev.swiftboot.game.startup.mixin.mods;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.swiftboot.game.startup.RecentShapes;
import java.util.Collection;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

/** Merry Making combines up to 19 parts for every candle holder state, but only the direction matters. */
@Pseudo
@Mixin(targets = "com.mamailes.merrymaking.util.MMHShapes")
abstract class MerryMakingShapesMixin {
    @Unique
    private static final RecentShapes SWIFTBOOT$RECENT = new RecentShapes();

    @WrapMethod(method = "combineShapes")
    private static VoxelShape swiftboot$combineCached(Collection<VoxelShape> shapes, Operation<VoxelShape> combine) {
        return SWIFTBOOT$RECENT.combine(shapes, () -> combine.call(shapes));
    }
}
