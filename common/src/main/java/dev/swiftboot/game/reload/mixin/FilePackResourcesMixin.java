package dev.swiftboot.game.reload.mixin;

import dev.swiftboot.game.reload.CachedZipListing;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Vanilla scans the whole zip to list one folder, and mods list thousands of folders. */
@Mixin(FilePackResources.class)
abstract class FilePackResourcesMixin {
    @Unique
    private final CachedZipListing swiftboot$listing = new CachedZipListing();

    @Shadow
    private String addPrefix(String path) {
        throw new AssertionError();
    }

    @Redirect(method = "listResources", at = @At(value = "INVOKE", target = "Ljava/util/zip/ZipFile;entries()Ljava/util/Enumeration;", remap = false))
    private Enumeration<? extends ZipEntry> swiftboot$listFolder(ZipFile zip, PackType type, String namespace, String path, PackResources.ResourceOutput output) {
        return swiftboot$listing.of(zip).startingWith(addPrefix(type.getDirectory() + "/" + namespace + "/" + path + "/"));
    }
}
