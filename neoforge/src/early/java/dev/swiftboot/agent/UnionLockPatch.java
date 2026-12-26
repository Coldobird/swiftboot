package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.tree.*;

/**
 * SecureJarHandler holds a global lock while opening a jar, only to protect its map. With a concurrent map several
 * threads can open jars at once.
 */
final class UnionLockPatch implements Agent.Patch {
    @Override
    public boolean apply(ClassNode node) {
        if (!Hooks.isRegistered(Hooks.CONCURRENT_MAPS)) {
            return false;
        }
        MethodNode open = HookCode.method(node, "newFileSystemInternal",
            "(Ljava/lang/String;Lcpw/mods/niofs/union/UnionPathFilter;[Ljava/nio/file/Path;)Lcpw/mods/niofs/union/UnionFileSystem;");
        MethodNode remove = HookCode.method(node, "removeFileSystem", "(Lcpw/mods/niofs/union/UnionFileSystem;)V");
        if (open == null || remove == null) {
            return false;
        }
        for (MethodNode method : new MethodNode[]{open, remove}) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == MONITORENTER || insn.getOpcode() == MONITOREXIT) {
                    method.instructions.set(insn, new InsnNode(POP));
                }
            }
        }
        return true;
    }
}
