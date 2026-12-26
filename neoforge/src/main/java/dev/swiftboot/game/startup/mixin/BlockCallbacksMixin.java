package dev.swiftboot.game.startup.mixin;

import dev.swiftboot.game.startup.BlockStateIds;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.neoforged.neoforge.registries.NeoForgeRegistryCallbacks$BlockCallbacks", remap = false)
public abstract class BlockCallbacksMixin {
    @Inject(method = "onBake", at = @At("HEAD"))
    private void swiftboot$reserveStateIds(Registry<Block> blocks, CallbackInfo callback) {
        BlockStateIds.reserve(blocks);
    }
}
