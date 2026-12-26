package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.tree.*;

/** Lets the start timer add to the line about memory in the loader's own loading window. */
final class WindowTextPatch implements Patch {
    @Override
    public boolean apply(ClassNode node) {
        MethodNode text = HookCode.method(node, "text", "()Ljava/lang/String;");
        if (text == null) {
            return false;
        }
        for (AbstractInsnNode insn : text.instructions.toArray()) {
            if (insn.getOpcode() == ARETURN) {
                InsnList code = HookCode.find(Hooks.WINDOW_TEXT);
                code.add(new InsnNode(SWAP));
                code.add(HookCode.apply());
                code.add(new TypeInsnNode(CHECKCAST, "java/lang/String"));
                text.instructions.insertBefore(insn, code);
            }
        }
        return true;
    }
}
