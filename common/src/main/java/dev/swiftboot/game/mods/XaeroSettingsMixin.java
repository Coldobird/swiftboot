package dev.swiftboot.game.mods;

import dev.swiftboot.game.network.XaeroFiles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Xaero's settings are loaded at this point, long before the first request. */
@Pseudo
@Mixin(targets = "xaero.lib.common.config.channel.ConfigChannelCommonInit", remap = false)
abstract class XaeroSettingsMixin {
    @Inject(method = "handle", at = @At("RETURN"))
    private void swiftboot$download(CallbackInfo done) {
        if (swiftboot$isInternetAllowed()) {
            XaeroFiles.downloads().start();
        }
    }

    // Xaero checks this before every request.
    @Unique
    private static boolean swiftboot$isInternetAllowed() {
        try {
            Class<?> library = Class.forName("xaero.lib.XaeroLib");
            Object option = Class.forName("xaero.lib.common.config.primary.option.LibPrimaryCommonConfigOptions")
                .getField("ALLOW_INTERNET").get(null);
            Object channel = library.getMethod("getLibConfigChannel").invoke(library.getField("INSTANCE").get(null));
            Object settings = channel.getClass().getMethod("getPrimaryCommonConfigManager").invoke(channel);
            Class<?> optionType = Class.forName("xaero.lib.common.config.option.ConfigOption");
            return Boolean.TRUE.equals(settings.getClass().getMethod("getEffective", optionType).invoke(settings, option));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
