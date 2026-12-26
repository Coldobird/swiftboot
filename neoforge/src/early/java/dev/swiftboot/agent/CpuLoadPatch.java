package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import com.sun.management.OperatingSystemMXBean;
import java.util.function.Function;
import org.objectweb.asm.tree.*;

/**
 * NeoForge's loading screen polls CPU load twice a second. On Windows each call burns about 300 ms of CPU. Computing
 * it from the process CPU time since the last call gives the same number.
 */
final class CpuLoadPatch implements Agent.Patch {
    static final String HOOK = "swiftboot.cpuLoad";

    // share of total CPU used by this process since the last call
    static final class CpuLoad implements Function<Object, Object> {
        private long lastUsed;
        private long lastTime;

        @Override
        public synchronized Object apply(Object system) {
            OperatingSystemMXBean bean = (OperatingSystemMXBean) system;
            long used = bean.getProcessCpuTime();
            long now = System.nanoTime();
            double available = (double) (now - lastTime) * bean.getAvailableProcessors();
            double load = lastTime == 0 || available <= 0 ? 0 : Math.min(1, (used - lastUsed) / available);
            lastUsed = used;
            lastTime = now;
            return load;
        }
    }

    @Override
    public boolean apply(ClassNode node) {
        MethodNode update = HookCode.method(node, "update", "()V");
        if (update == null) {
            return false;
        }
        for (AbstractInsnNode insn : update.instructions) {
            if (insn instanceof MethodInsnNode call && call.name.equals("getProcessCpuLoad") && call.desc.equals("()D")) {
                InsnList code = HookCode.push(HOOK, "java/util/function/Function");
                code.add(new InsnNode(SWAP));
                code.add(HookCode.apply());
                code.add(new TypeInsnNode(CHECKCAST, "java/lang/Double"));
                code.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Double", "doubleValue", "()D"));
                update.instructions.insert(call, code);
                update.instructions.remove(call);
                return true;
            }
        }
        return false;
    }
}
