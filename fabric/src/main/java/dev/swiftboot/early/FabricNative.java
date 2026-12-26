package dev.swiftboot.early;

import java.nio.file.Path;

/** The faster calls about files from the part written in Rust, as early as Fabric lets a mod run. */
public final class FabricNative {
    private FabricNative() {
    }

    public static void begin(Path cache) {
        NativeCode.beginEarly(cache);
    }
}
