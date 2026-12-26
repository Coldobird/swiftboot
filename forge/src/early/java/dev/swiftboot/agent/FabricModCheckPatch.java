package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.ALOAD;
import static org.objectweb.asm.Opcodes.F_SAME;
import static org.objectweb.asm.Opcodes.GETSTATIC;
import static org.objectweb.asm.Opcodes.ICONST_0;
import static org.objectweb.asm.Opcodes.IF_ACMPNE;
import static org.objectweb.asm.Opcodes.IRETURN;

import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Lets Connector skip jars that can't be Fabric mods. It normally opens every mod a second time to check. */
final class FabricModCheckPatch implements Agent.Patch {
    @Override
    public boolean apply(ClassNode node) {
        MethodNode check = HookCode.method(node, "isFabricModJar", "(Ljava/nio/file/Path;)Z");
        if (check == null || !Hooks.isRegistered(Agent.MAY_BE_FABRIC)) {
            return false;
        }
        LabelNode proceed = new LabelNode();
        InsnList code = HookCode.find(Agent.MAY_BE_FABRIC);
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(HookCode.apply());
        code.add(new FieldInsnNode(GETSTATIC, "java/lang/Boolean", "FALSE", "Ljava/lang/Boolean;"));
        code.add(new JumpInsnNode(IF_ACMPNE, proceed));
        code.add(new InsnNode(ICONST_0));
        code.add(new InsnNode(IRETURN));
        code.add(proceed);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        check.instructions.insert(code);
        return true;
    }
}
