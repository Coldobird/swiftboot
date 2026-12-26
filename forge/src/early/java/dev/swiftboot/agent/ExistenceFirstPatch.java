package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.tree.*;

/**
 * SecureJarHandler runs a jar's filter before checking that the file exists. For a missing file that costs an
 * exception, and nearly all the files Mixin and the class loaders ask for are missing.
 */
final class ExistenceFirstPatch implements Agent.Patch {
    @Override
    public boolean apply(ClassNode node) {
        MethodNode filter = HookCode.method(node, "testFilter", "(Ljava/nio/file/Path;Ljava/nio/file/Path;)Z");
        if (filter == null || !Hooks.isRegistered(Agent.MAY_EXIST)) {
            return false;
        }
        LabelNode proceed = new LabelNode();
        InsnList code = HookCode.push(Agent.MAY_EXIST, "java/util/function/Predicate");
        code.add(new VarInsnNode(ALOAD, 1));
        code.add(new MethodInsnNode(INVOKEINTERFACE, "java/util/function/Predicate", "test", "(Ljava/lang/Object;)Z", true));
        code.add(new JumpInsnNode(IFNE, proceed));
        code.add(new InsnNode(ICONST_0));
        code.add(new InsnNode(IRETURN));
        code.add(proceed);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        filter.instructions.insert(code);
        return true;
    }
}
