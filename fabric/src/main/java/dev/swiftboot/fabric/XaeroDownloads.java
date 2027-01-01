package dev.swiftboot.fabric;

import dev.swiftboot.early.Background;
import dev.swiftboot.game.network.XaeroFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Starts the downloads of Xaero's maps with the game if the player's settings allow them. */
final class XaeroDownloads {
    private XaeroDownloads() {
    }

    static void begin(Path config) {
        Background.start("Xaero's files", () -> {
            if (areAllowed(config.resolve("xaero/lib/common.cfg"))) {
                XaeroFiles.downloads().start();
            }
        });
    }

    // without the file, XaeroSettingsMixin starts them when the settings are loaded
    private static boolean areAllowed(Path settings) {
        try {
            return Files.isRegularFile(settings)
                && Files.readAllLines(settings).stream().anyMatch(line -> line.replace(" ", "").equals("allow_internet_access=true"));
        } catch (IOException e) {
            return false;
        }
    }
}
