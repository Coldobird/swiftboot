package dev.swiftboot.game.mods;

import dev.swiftboot.game.startup.PicturesAhead;
import java.util.Iterator;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** FancyMenu loads the pictures of a slideshow or panorama one after another while the game waits. */
@Pseudo
@Mixin(targets = "de.keksuccino.fancymenu.util.resource.preload.ResourcePreLoader", remap = false)
abstract class FancyMenuPreloadMixin {
    @Redirect(method = {"preLoadSlideshow", "preLoadCubicPanorama"}, at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"))
    private static Iterator<?> swiftboot$loadAhead(List<?> pictures) {
        return new PicturesAhead<>(pictures);
    }
}
