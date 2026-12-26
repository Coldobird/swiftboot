package dev.swiftboot.forge;

import net.minecraftforge.fml.common.Mod;

@Mod("swiftboot")
public final class Swiftboot {
    public Swiftboot() {
        // all classes the agent patches are loaded before the first mod is constructed
        if (System.getProperties().remove("swiftboot.detach") instanceof Runnable detach) {
            detach.run();
        }
    }
}
