package dev.swiftboot.early;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Turns the early menu off if the last launch with it didn't finish loading. */
final class EarlyMenuSafety {
    /**
     * {@code Consumer<Boolean>}, true when loading starts, false once it finished or the player quit. Not set if the early
     * menu is off.
     */
    static final String HOOK = "swiftboot.earlyMenuRisk";

    private final Path marker;
    private final InstalledMods mods;

    EarlyMenuSafety(Path marker, InstalledMods mods) {
        this.marker = marker;
        this.mods = mods;
    }

    void begin() {
        try {
            String installed = mods.describeJars();
            if (installed.equals(AtomicFiles.readOrEmpty(marker))) {
                System.out.println("[Swiftboot] The last launch with the early menu did not finish, so it is off until the mods change");
                return;
            }
            System.getProperties().put(HOOK, (Consumer<Boolean>) risky -> updateMarker(risky, installed));
        } catch (IOException e) {
            System.err.println("[Swiftboot] Early menu disabled: " + e);
        }
    }

    private void updateMarker(boolean risky, String installed) {
        try {
            if (risky) {
                AtomicFiles.write(marker, installed.getBytes(StandardCharsets.UTF_8));
            } else {
                Files.deleteIfExists(marker);
            }
        } catch (IOException e) {
            System.err.println("[Swiftboot] Could not save the early menu state: " + e);
        }
    }
}
