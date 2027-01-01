package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import java.util.function.Function;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.WorldData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldOpenFlows.class)
abstract class WorldOpenFlowsMixin {
    @Inject(method = "loadLevel", at = @At("HEAD"), cancellable = true)
    private void swiftboot$finishBeforeWorld(Screen previous, String name, CallbackInfo info) {
        if (!EarlyMenu.finishFor("a world", () -> swiftboot$self().loadLevel(previous, name))) {
            info.cancel();
        }
    }

    @Inject(method = "createFreshLevel", at = @At("HEAD"), cancellable = true)
    private void swiftboot$finishBeforeNewWorld(String name, LevelSettings settings, WorldOptions options, Function<RegistryAccess, WorldDimensions> dimensions, CallbackInfo info) {
        if (!EarlyMenu.finishFor("a world", () -> swiftboot$self().createFreshLevel(name, settings, options, dimensions))) {
            info.cancel();
        }
    }

    @Inject(method = "createLevelFromExistingSettings", at = @At("HEAD"), cancellable = true)
    private void swiftboot$finishBeforePreparedWorld(LevelStorageSource.LevelStorageAccess storage, ReloadableServerResources resources,
                                                     LayeredRegistryAccess<RegistryLayer> registries, WorldData data, CallbackInfo info) {
        if (!EarlyMenu.finishFor("a world", () -> swiftboot$self().createLevelFromExistingSettings(storage, resources, registries, data))) {
            info.cancel();
        }
    }

    @Unique
    private WorldOpenFlows swiftboot$self() {
        return (WorldOpenFlows) (Object) this;
    }
}
