package dev.swiftboot.game.mods;

import java.awt.image.RenderedImage;
import java.io.IOException;
import java.io.OutputStream;
import javax.imageio.ImageIO;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** ImageIO writes a temp file for every image KubeJS wants in memory, and antivirus scans each one. */
@Pseudo
@Mixin(targets = "dev.latvian.mods.kubejs.client.LoadedTexture", remap = false)
abstract class KubeJsTexturesMixin {
    @Redirect(method = "toBytes", at = @At(value = "INVOKE",
        target = "Ljavax/imageio/ImageIO;write(Ljava/awt/image/RenderedImage;Ljava/lang/String;Ljava/io/OutputStream;)Z"))
    private boolean swiftboot$writeInMemory(RenderedImage image, String format, OutputStream out) throws IOException {
        try (ImageOutputStream memory = new MemoryCacheImageOutputStream(out)) {
            return ImageIO.write(image, format, memory);
        }
    }
}
