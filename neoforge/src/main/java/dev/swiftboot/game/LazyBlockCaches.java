package dev.swiftboot.game;

import dev.swiftboot.game.mixin.BlockStateBaseAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.LoadingModList;
import org.embeddedt.modernfix.duck.IBlockState;

public final class LazyBlockCaches {
    private static final boolean MODERNFIX = LoadingModList.get().getModFileById("modernfix") != null;

    private LazyBlockCaches() {
    }

    public static void refreshFluid(BlockState state) {
        if (MODERNFIX && ModernFix.refreshFluid(state)) {
            return;
        }
        state.initCache();
    }

    // separate class so ModernFix is only loaded if it's there
    private static final class ModernFix {
        static boolean refreshFluid(BlockState state) {
            if (!((Object) state instanceof IBlockState lazy)) {
                return false;
            }
            // ModernFix trusts a non-empty fluid even if the cache is invalid, so update it now
            ((BlockStateBaseAccessor) state).swiftboot$setFluidState(BlockFluids.of(state));
            lazy.clearCache();
            return true;
        }
    }
}
