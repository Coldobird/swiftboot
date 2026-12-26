package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

record CallHookPatch(String method, String owner, String name, String desc, String hook) implements Agent.Patch {
    @Override
    public boolean apply(ClassNode node) {
        if (!Hooks.isRegistered(hook)) {
            return false;
        }
        MethodNode caller = null;
        MethodInsnNode target = null;
        for (MethodNode candidate : node.methods) {
            if (!candidate.name.equals(method)) {
                continue;
            }
            for (AbstractInsnNode insn : candidate.instructions) {
                if (insn.getOpcode() == INVOKESTATIC && insn instanceof MethodInsnNode call
                        && call.owner.equals(owner) && call.name.equals(name) && call.desc.equals(desc)) {
                    if (target != null) {
                        return false;
                    }
                    caller = candidate;
                    target = call;
                }
            }
        }
        if (target == null) {
            return false;
        }
        InsnList code = HookCode.find(hook);
        code.add(new InsnNode(SWAP));
        code.add(HookCode.apply());
        code.add(new TypeInsnNode(CHECKCAST, Type.getReturnType(desc).getInternalName()));
        caller.instructions.insertBefore(target, code);
        caller.instructions.remove(target);
        return true;
    }
}
