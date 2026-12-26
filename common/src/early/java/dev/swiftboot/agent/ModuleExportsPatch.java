package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.tree.*;

/** Uses {@link ExportConflicts} to skip most of the JDK's check for packages a module gets from two others. */
final class ModuleExportsPatch implements Agent.Patch {
    static final String HOOK = "swiftboot.exports";

    @Override
    public boolean apply(ClassNode node) {
        MethodNode method = HookCode.method(node, "checkExportSuppliers", "(Ljava/util/Map;)V");
        if (method == null) {
            return false;
        }
        // graph = hook(graph), or unchanged if there is no hook
        InsnList code = HookCode.find(HOOK);
        code.add(new VarInsnNode(ALOAD, 1));
        code.add(HookCode.apply());
        code.add(new TypeInsnNode(CHECKCAST, "java/util/Map"));
        code.add(new VarInsnNode(ASTORE, 1));
        method.instructions.insert(code);
        return true;
    }
}
