package dev.swiftboot.game;

import dev.swiftboot.game.startup.SoundDevicePrefetch;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod("swiftboot")
public final class Swiftboot {
    public Swiftboot(ModContainer mod) {
        // all classes the agent patches are loaded before the first mod is constructed
        if (System.getProperties().remove("swiftboot.detach") instanceof Runnable detach) {
            detach.run();
        }
        if (FMLEnvironment.dist.isClient()) {
            SoundDevicePrefetch.start();
            ConfigButton.add(mod);
        }
    }
}
