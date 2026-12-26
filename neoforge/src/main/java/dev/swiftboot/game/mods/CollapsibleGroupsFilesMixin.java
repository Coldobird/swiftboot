package dev.swiftboot.game.mods;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Collapsible Groups checks that none of its files links to another folder. It resolves the whole path of each file
 * and of the folder every time, about 2 ms per file on Windows. Only links need that.
 */
@Pseudo
@Mixin(targets = "com.starskyxiii.collapsible_groups.group.GroupResourceLoader", remap = false)
abstract class CollapsibleGroupsFilesMixin {
    @Redirect(method = "readDirectory", at = @At(value = "INVOKE",
        target = "Ljava/nio/file/Path;toRealPath([Ljava/nio/file/LinkOption;)Ljava/nio/file/Path;"))
    private static Path swiftboot$resolveOnlyLinks(Path path, LinkOption[] options, Path folder, @Share("folder") LocalRef<Path> realFolder) throws IOException {
        if (realFolder.get() == null) {
            realFolder.set(folder.toRealPath(options));
        }
        if (path == folder) {
            return realFolder.get();
        }
        boolean plain = folder.equals(path.getParent()) && Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isRegularFile();
        return plain ? realFolder.get().resolve(path.getFileName()) : path.toRealPath(options);
    }
}
