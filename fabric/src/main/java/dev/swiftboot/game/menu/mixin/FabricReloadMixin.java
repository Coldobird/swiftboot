package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.Unit;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Goes around the whole method, because Fabric API changes the call inside it that the other loaders replace. */
// before other mods, which would otherwise see the method start twice
@Mixin(value = ReloadableResourceManager.class, priority = 1)
abstract class FabricReloadMixin {
    @Shadow
    @Final
    private PackType type;
    @Shadow
    @Final
    private List<PreparableReloadListener> listeners;

    @Shadow
    public abstract ReloadInstance createReload(Executor workers, Executor game, CompletableFuture<Unit> start, List<PackResources> packs);

    @Inject(method = "createReload", at = @At("HEAD"), cancellable = true)
    private void swiftboot$showMenuEarly(Executor workers, Executor game, CompletableFuture<Unit> start, List<PackResources> packs,
                                         CallbackInfoReturnable<ReloadInstance> info) {
        if (type != PackType.CLIENT_RESOURCES || EarlyMenu.isStarting()) {
            return;
        }
        EarlyMenu menu = EarlyMenu.create(listeners);
        if (menu != null) {
            info.setReturnValue(menu.start(() -> createReload(workers, game, start, packs)));
        }
    }
}
