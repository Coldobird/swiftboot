package dev.swiftboot.early;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Turns off bytecode verification until the menu if the same mods already got there with it on. After a launch that
 * didn't finish, everything is verified again.
 */
final class BytecodeChecks {
    /** {@code Runnable}, called by the game mod when the loading screen closes */
    static final String MENU_HOOK = "swiftboot.menuShown";
    /** {@code Runnable}, called by the game mod when everything loaded without errors */
    static final String LOADED_HOOK = "swiftboot.loaded";
    private static final String FLAG = "BytecodeVerificationRemote";

    private final Path file;
    private final InstalledMods mods;
    private JvmFlag disabledFlag;

    BytecodeChecks(Path file, InstalledMods mods) {
        this.file = file;
        this.mods = mods;
    }

    void begin() {
        try {
            String installed = mods.describe();
            boolean unchanged = installed.equals(AtomicFiles.readOrEmpty(file));
            // written again once this launch succeeds
            Files.deleteIfExists(file);
            Optional<JvmFlag> flag = unchanged ? JvmFlag.find(FLAG).filter(JvmFlag::isOn) : Optional.empty();
            if (flag.isPresent()) {
                disabledFlag = flag.get();
                disabledFlag.set(false);
                System.out.println("[Swiftboot] Mods unchanged since the last launch, skipping bytecode verification");
            }
            System.getProperties().put(MENU_HOOK, (Runnable) this::menuShown);
            System.getProperties().put(LOADED_HOOK, (Runnable) () -> loaded(installed));
        } catch (Throwable e) {
            System.err.println("[Swiftboot] Could not skip bytecode verification: " + e);
        }
    }

    private void menuShown() {
        if (disabledFlag != null) {
            disabledFlag.set(true);
        }
    }

    private void loaded(String installed) {
        try {
            AtomicFiles.write(file, installed.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("[Swiftboot] Could not save the verified mod list: " + e);
        }
    }
}
