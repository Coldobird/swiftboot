package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Turns off bytecode verification until the menu if the same mods already got there with it on. After a launch that
 * didn't finish, everything is verified again.
 *
 * <p>Verification stays on until the game starts, because verifying a mixin plugin also loads the other classes it uses. Mixin refuses to
 * load them later if they are in the same package as the mixins.
 */
final class BytecodeChecks {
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
                Hooks.put(Hooks.GAME_STARTS, (Runnable) () -> gameStarts(flag.get()));
            }
            Hooks.put(Hooks.MENU_SHOWN, (Runnable) this::menuShown);
            Hooks.put(Hooks.LOADED, (Runnable) () -> loaded(installed));
        } catch (Throwable e) {
            Log.problem("Could not skip bytecode verification", e);
        }
    }

    private void gameStarts(JvmFlag flag) {
        flag.set(false);
        disabledFlag = flag;
        Log.print("Mods unchanged since the last launch, skipping bytecode verification");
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
            Log.problem("Could not save the verified mod list", e);
        }
    }
}
