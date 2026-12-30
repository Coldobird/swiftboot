package dev.swiftboot.game.mods;

import dev.swiftboot.game.menu.StartProgress;
import dev.swiftboot.game.startup.ListedFiles;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * KubeJS checks the type of every file, which the listing already knows, and then if it can be read. Do the read
 * checks in parallel.
 */
@Pseudo
@Mixin(targets = {"dev.latvian.mods.kubejs.script.data.KubeFileResourcePack", "dev.latvian.mods.kubejs.script.data.GeneratedResourcePack"}, remap = false)
abstract class KubeJsFilesMixin {
    // set once our listing ran; if only the filter redirects applied, the original checks stay
    @Unique
    private static volatile boolean swiftboot$checked;
    // KubeJS goes over the same files two or three times during startup
    @Unique
    private static final Set<Path> SWIFTBOOT$READABLE = ConcurrentHashMap.newKeySet();

    @Redirect(method = "tryWalk", at = @At(value = "INVOKE",
        target = "Ljava/nio/file/Files;walk(Ljava/nio/file/Path;[Ljava/nio/file/FileVisitOption;)Ljava/util/stream/Stream;"))
    private static Stream<Path> swiftboot$listFilesToScan(Path folder, FileVisitOption[] options) throws IOException {
        return swiftboot$listFiles(folder);
    }

    @Redirect(method = "getGenerated", at = @At(value = "INVOKE",
        target = "Ljava/nio/file/Files;walk(Ljava/nio/file/Path;[Ljava/nio/file/FileVisitOption;)Ljava/util/stream/Stream;"))
    private Stream<Path> swiftboot$listFilesOfPack(Path folder, FileVisitOption[] options) throws IOException {
        return swiftboot$listFiles(folder);
    }

    @Unique
    private static Stream<Path> swiftboot$listFiles(Path folder) throws IOException {
        Stream<Path> files = ListedFiles.below(folder).parallelStream().filter(file -> swiftboot$isReadable(file)).toList().stream();
        swiftboot$checked = true;
        return files;
    }

    @Unique
    private static boolean swiftboot$isReadable(Path file) {
        if (StartProgress.isMenuShown()) {
            SWIFTBOOT$READABLE.clear();
            return Files.isReadable(file);
        }
        if (SWIFTBOOT$READABLE.contains(file)) {
            return true;
        }
        if (!Files.isReadable(file)) {
            return false;
        }
        SWIFTBOOT$READABLE.add(file);
        return true;
    }

    @Redirect(method = "scanForInvalidFiles", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;", ordinal = 0),
        slice = @Slice(from = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;flatMap(Ljava/util/function/Function;)Ljava/util/stream/Stream;")))
    private static Stream<Path> swiftboot$acceptListedFiles(Stream<Path> files, Predicate<Path> check) {
        return files.filter(file -> swiftboot$checked || check.test(file));
    }

    @Redirect(method = "getGenerated", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;", ordinal = 0),
        slice = @Slice(from = @At(value = "INVOKE", target = "Ljava/nio/file/Files;walk(Ljava/nio/file/Path;[Ljava/nio/file/FileVisitOption;)Ljava/util/stream/Stream;")))
    private Stream<Path> swiftboot$acceptFiles(Stream<Path> files, Predicate<Path> check) {
        return files.filter(file -> swiftboot$checked || check.test(file));
    }

    @Redirect(method = "scanForInvalidFiles", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;", ordinal = 1),
        slice = @Slice(from = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;flatMap(Ljava/util/function/Function;)Ljava/util/stream/Stream;")))
    private static Stream<Path> swiftboot$acceptReadableListedFiles(Stream<Path> files, Predicate<Path> check) {
        return files.filter(file -> swiftboot$checked || check.test(file));
    }

    @Redirect(method = "getGenerated", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;", ordinal = 1),
        slice = @Slice(from = @At(value = "INVOKE", target = "Ljava/nio/file/Files;walk(Ljava/nio/file/Path;[Ljava/nio/file/FileVisitOption;)Ljava/util/stream/Stream;")))
    private Stream<Path> swiftboot$acceptReadableFiles(Stream<Path> files, Predicate<Path> check) {
        return files.filter(file -> swiftboot$checked || check.test(file));
    }
}
