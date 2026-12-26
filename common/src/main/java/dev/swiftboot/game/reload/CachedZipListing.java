package dev.swiftboot.game.reload;

import java.lang.ref.SoftReference;
import java.util.zip.ZipFile;

public final class CachedZipListing {
    private SoftReference<ZipListing> cached = new SoftReference<>(null);

    public synchronized ZipListing of(ZipFile zip) {
        ZipListing listing = cached.get();
        if (listing == null || !listing.isOf(zip)) {
            listing = new ZipListing(zip);
            cached = new SoftReference<>(listing);
        }
        return listing;
    }
}
