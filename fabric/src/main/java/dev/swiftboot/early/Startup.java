package dev.swiftboot.early;

import java.nio.file.Path;

public final class Startup {
    private Startup() {
    }

    /**
     * @param versions of Swiftboot and what it runs on, for the log
     * @return the folder for Swiftboot's files
     */
    public static Path begin(Path game, String versions) {
        SharedStart start = SharedStart.begin(game, versions);
        Path cache = SharedStart.cacheIn(game);
        if (start.settings().usesDll() && NativeCode.install(cache)) {
            NativeCode.closeInBackground();
        }
        start.logUntilLoaded();
        return cache;
    }
}
