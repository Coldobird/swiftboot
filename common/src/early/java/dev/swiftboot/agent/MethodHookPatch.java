package dev.swiftboot.agent;

import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

record MethodHookPatch(String name, String desc, String startHook, String endHook) implements Agent.Patch {
    static MethodHookPatch atStart(String name, String desc, String hook) {
        return new MethodHookPatch(name, desc, hook, null);
    }

    @Override
    public boolean apply(ClassNode node) {
        MethodNode method = HookCode.method(node, name, desc);
        if (method == null) {
            return false;
        }
        if (endHook != null) {
            HookCode.atEnd(method, endHook);
        }
        if (startHook != null) {
            HookCode.atStart(method, startHook);
        }
        return true;
    }
}
