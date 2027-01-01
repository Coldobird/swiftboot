package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Re-creating a world loads its datapacks before the next screen opens. */
@Mixin(WorldSelectionList.WorldListEntry.class)
abstract class WorldListEntryMixin {
    @Inject(method = "recreateWorld", at = @At("HEAD"), cancellable = true)
    private void swiftboot$finishBeforeDatapacks(CallbackInfo info) {
        WorldSelectionList.WorldListEntry entry = (WorldSelectionList.WorldListEntry) (Object) this;
        if (!EarlyMenu.finishFor("a world", entry::recreateWorld)) {
            info.cancel();
        }
    }
}
