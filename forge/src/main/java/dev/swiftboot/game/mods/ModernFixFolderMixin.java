package dev.swiftboot.game.mods;

import dev.swiftboot.game.startup.FolderFiles;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.stream.Stream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** ModernFix lists every mod's files. For folders (gun packs) that's two extra system calls per file. */
@Pseudo
@Mixin(targets = "org.embeddedt.modernfix.resources.PackResourcesCacheEngine", remap = false)
abstract class ModernFixFolderMixin {
    @Redirect(method = "*", at = @At(value = "INVOKE",
        target = "Ljava/nio/file/Files;find(Ljava/nio/file/Path;ILjava/util/function/BiPredicate;[Ljava/nio/file/FileVisitOption;)Ljava/util/stream/Stream;"))
    private static Stream<Path> swiftboot$listFolder(Path root, int depth, BiPredicate<Path, BasicFileAttributes> regular, FileVisitOption[] options) throws IOException {
        List<Path> files = FolderFiles.below(root);
        return files == null ? Files.find(root, depth, regular, options) : files.stream();
    }
}
