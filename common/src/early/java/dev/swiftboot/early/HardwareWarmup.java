package dev.swiftboot.early;

import oshi.SystemInfo;

/** Minecraft queries CPU details before bootstrap. Most of that is loading the native library. */
final class HardwareWarmup implements Runnable {
    @Override
    public void run() {
        new SystemInfo().getHardware().getProcessor();
    }
}
