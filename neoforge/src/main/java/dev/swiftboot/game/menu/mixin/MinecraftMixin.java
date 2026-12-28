package dev.swiftboot.game.menu.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.swiftboot.game.menu.EarlyMenu;
import dev.swiftboot.game.menu.MenuGame;
import dev.swiftboot.game.menu.StepFrames;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.CrashReport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.ResourceLoadStateTracker;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.util.thread.ReentrantBlockableEventLoop;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftMixin extends ReentrantBlockableEventLoop<Runnable> implements MenuGame {
    @Shadow
    @Final
    public MouseHandler mouseHandler;
    @Shadow
    public Screen screen;
    @Shadow
    private Overlay overlay;
    @Shadow
    private CompletableFuture<Void> pendingReload;

    private MinecraftMixin(String name) {
        super(name);
    }

    @Shadow
    public abstract RenderBuffers renderBuffers();

    @Shadow
    public abstract CompletableFuture<Void> reloadResourcePacks();

    @Shadow
    private void runTick(boolean runsTasks) {
        throw new AssertionError();
    }

    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static GameConfig swiftboot$noMenuForQuickPlay(GameConfig config) {
        if (config.quickPlay.isEnabled()) {
            EarlyMenu.disable();
        }
        return config;
    }

    // invoked reflectively because one parameter type isn't accessible
    @Override
    public void swiftboot$resourcesFailed(Throwable error) {
        try {
            for (Method method : Minecraft.class.getDeclaredMethods()) {
                if (method.getName().equals("rollbackResourcePacks") && method.getParameterCount() == 2) {
                    method.setAccessible(true);
                    method.invoke(this, error, null);
                    return;
                }
            }
        } catch (IllegalAccessException e) {
            error.addSuppressed(e);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException(e.getCause());
        }
        throw new IllegalStateException(error);
    }

    @Override
    public void swiftboot$runTask(Runnable task) {
        super.doRunTask(task);
    }

    @Override
    public void swiftboot$runFrame() {
        // a reload has to wait for the end of this one
        swiftboot$withoutWaitingReload(() -> runTick(false));
    }

    @Override
    public void swiftboot$withoutWaitingReload(Runnable work) {
        CompletableFuture<Void> requested = pendingReload;
        pendingReload = null;
        try {
            work.run();
        } finally {
            pendingReload = MenuGame.restoreReload(requested, pendingReload);
        }
    }

    @Override
    public boolean swiftboot$isReloadWaiting() {
        return pendingReload != null;
    }

    @Override
    public boolean swiftboot$startWaitingReload() {
        CompletableFuture<Void> requested = pendingReload;
        if (requested == null) {
            return false;
        }
        pendingReload = null;
        EarlyMenu.repeat(() -> reloadResourcePacks().thenRun(() -> requested.complete(null)));
        return true;
    }

    @Override
    public void swiftboot$dropFrame() {
        renderBuffers().bufferSource().endBatch();
        RenderSystem.getModelViewStack().clear();
        RenderSystem.applyModelViewMatrix();
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/neoforged/fml/loading/ImmediateWindowHandler;loadingOverlay(Ljava/util/function/Supplier;Ljava/util/function/Supplier;Ljava/util/function/Consumer;Z)Ljava/util/function/Supplier;", remap = false))
    private Consumer<Optional<Throwable>> swiftboot$wrapCallback(Consumer<Optional<Throwable>> callback) {
        return EarlyMenu.wrapGameCallback(callback);
    }

    @Inject(method = "setOverlay", at = @At("HEAD"), cancellable = true)
    private void swiftboot$beforeLoadingScreen(Overlay overlay, CallbackInfo info) {
        if (overlay != null && !EarlyMenu.beforeLoadingScreen(overlay)) {
            info.cancel();
        }
    }

    // the menu stays open until everything is loaded, then the next reload runs behind it too
    @Redirect(method = "runTick", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/client/Minecraft;pendingReload:Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Void> swiftboot$holdReload(Minecraft game) {
        if (pendingReload == null || EarlyMenu.holdReload() || EarlyMenu.canRepeat() && swiftboot$startWaitingReload()) {
            return null;
        }
        return pendingReload;
    }

    // mods treat this call as the end of loading
    @Redirect(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/ResourceLoadStateTracker;finishReload()V"))
    private void swiftboot$deferFinish(ResourceLoadStateTracker tracker) {
        if (!EarlyMenu.postponeFinish(tracker::finishReload)) {
            tracker.finishReload();
        }
    }

    @Inject(method = "runTick", at = @At("HEAD"))
    private void swiftboot$runNextStep(boolean render, CallbackInfo info) {
        EarlyMenu.beforeFrame(mouseHandler.xpos(), mouseHandler.ypos());
    }

    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay()V"))
    private void swiftboot$beforeShowing(boolean render, CallbackInfo info) {
        StepFrames.beforeShowing();
    }

    @Inject(method = "fillReport(Lnet/minecraft/CrashReport;)Lnet/minecraft/CrashReport;", at = @At("HEAD"))
    private void swiftboot$onCrash(CrashReport report, CallbackInfoReturnable<CrashReport> info) {
        EarlyMenu.crashed();
    }

    @Inject(method = "stop", at = @At("TAIL"))
    private void swiftboot$afterStop(CallbackInfo info) {
        EarlyMenu.closed();
    }

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void swiftboot$finishBeforeScreen(Screen screen, CallbackInfo info) {
        if (!EarlyMenu.beforeScreen(screen)) {
            info.cancel();
        }
    }

    @Inject(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;added()V"), cancellable = true)
    private void swiftboot$finishBeforeReplacedScreen(CallbackInfo info) {
        Screen opened = screen;
        // not initialized yet, so it can't be resized
        screen = null;
        if (EarlyMenu.beforeReplacedScreen(opened)) {
            screen = opened;
        } else {
            info.cancel();
        }
    }

    // like vanilla's reload during a reload, the game starts it later
    @Inject(method = "reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;", at = @At("HEAD"), cancellable = true)
    private void swiftboot$finishBeforeReload(CallbackInfoReturnable<CompletableFuture<Void>> info) {
        if (!EarlyMenu.finishForReload() && !(overlay instanceof LoadingOverlay)) {
            if (pendingReload == null) {
                pendingReload = new CompletableFuture<>();
            }
            info.setReturnValue(pendingReload);
        }
    }
}
