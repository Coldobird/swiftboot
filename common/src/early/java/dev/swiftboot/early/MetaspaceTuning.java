package dev.swiftboot.early;

import dev.swiftboot.agent.Log;

/**
 * The JVM runs a GC every few megabytes of new metaspace, which is useless while classes are still loading. Use bigger
 * steps until the menu.
 */
final class MetaspaceTuning {
    private static final long STEP = 256L << 20;
    // anything above this means no limit
    private static final long UNLIMITED = 1L << 40;

    private JvmFlag step;
    private long defaultStep;

    void begin() {
        try {
            if (Long.compareUnsigned(JvmFlag.size("MaxMetaspaceSize").bytes(), UNLIMITED) < 0) {
                return;
            }
            JvmFlag found = JvmFlag.size("MinMetaspaceExpansion");
            defaultStep = found.bytes();
            if (defaultStep > 0 && defaultStep < STEP) {
                found.setBytes(STEP);
                step = found;
            }
        } catch (Throwable e) {
            Log.problem("Could not raise the metaspace step size", e);
        }
    }

    void finish() {
        if (step != null) {
            step.setBytes(defaultStep);
        }
    }
}
