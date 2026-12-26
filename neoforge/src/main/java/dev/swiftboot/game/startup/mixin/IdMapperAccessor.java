package dev.swiftboot.game.startup.mixin;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.core.IdMapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(IdMapper.class)
public interface IdMapperAccessor {
    @Accessor("tToId")
    Reference2IntMap<?> swiftboot$getIds();
}
