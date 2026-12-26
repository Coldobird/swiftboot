package dev.swiftboot.game;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("swiftboot")
public final class Swiftboot {
    public Swiftboot() {
        // all classes the agent patches are loaded before the first mod is constructed
        if (System.getProperties().remove("swiftboot.detach") instanceof Runnable detach) {
            detach.run();
        }
        if (FMLEnvironment.dist.isClient()) {
            ConfigButton.add();
        }
    }
}
