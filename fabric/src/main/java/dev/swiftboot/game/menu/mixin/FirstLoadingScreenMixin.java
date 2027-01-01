package dev.swiftboot.game.menu.mixin;

import dev.swiftboot.game.menu.EarlyMenu;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The first loading screen, each loader creates it in its own way. */
@Mixin(Minecraft.class)
abstract class FirstLoadingScreenMixin {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;<init>(Lnet/minecraft/client/Minecraft;Lnet/minecraft/server/packs/resources/ReloadInstance;Ljava/util/function/Consumer;Z)V"))
    private Consumer<Optional<Throwable>> swiftboot$wrapCallback(Consumer<Optional<Throwable>> callback) {
        return EarlyMenu.wrapGameCallback(callback);
    }
}
