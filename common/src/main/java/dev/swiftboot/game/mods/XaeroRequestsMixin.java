package dev.swiftboot.game.mods;

import dev.swiftboot.game.network.XaeroFiles;
import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = {"xaero.lib.patreon.Patreon", "xaero.common.misc.Internet", "xaero.map.misc.Internet"}, remap = false)
abstract class XaeroRequestsMixin {
    @Redirect(
        method = {"checkPatreon", "checkModVersion*"},
        at = @At(value = "INVOKE", target = "Ljava/net/URL;openConnection()Ljava/net/URLConnection;"))
    private static URLConnection swiftboot$useDownloaded(URL url) throws IOException {
        return XaeroFiles.downloads().open(url);
    }
}
