package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import java.lang.reflect.Field;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/**
 * Mixin looks up the name of every instruction it touches, for error messages, by reflecting over all fields of
 * {@link Opcodes}. Use a switch.
 */
final class OpcodeNamesPatch implements Agent.Patch {
    // Mixin starts its search after this field
    private static final String START = "UNINITIALIZED_THIS";

    @Override
    public boolean apply(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals("getOpcodeName") && method.desc.equals("(ILjava/lang/String;I)Ljava/lang/String;")) {
                return patch(method);
            }
        }
        return false;
    }

    private static boolean patch(MethodNode method) {
        LabelNode original = new LabelNode();
        LabelNode[] cases = new LabelNode[IFNONNULL];
        InsnList names = new InsnList();
        for (int opcode = 1; opcode <= cases.length; opcode++) {
            String name = lookUp(opcode);
            if (name == null) {
                cases[opcode - 1] = original;
                continue;
            }
            names.add(cases[opcode - 1] = new LabelNode());
            names.add(new FrameNode(F_SAME, 0, null, 0, null));
            names.add(new LdcInsnNode(name));
            names.add(new InsnNode(ARETURN));
        }
        InsnList code = new InsnList();
        code.add(new LdcInsnNode(START));
        code.add(new VarInsnNode(ALOAD, 1));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z"));
        code.add(new JumpInsnNode(IFEQ, original));
        code.add(new VarInsnNode(ILOAD, 0));
        code.add(new TableSwitchInsnNode(1, cases.length, original, cases));
        code.add(names);
        code.add(original);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        method.instructions.insert(code);
        return true;
    }

    // same result as Mixin's search for opcodes >= 1, null if there's no name
    private static String lookUp(int opcode) {
        boolean started = false;
        for (Field field : Opcodes.class.getDeclaredFields()) {
            started |= field.getName().equals(START);
            try {
                if (started && field.getType() == int.class && field.getInt(null) == opcode) {
                    return field.getName();
                }
            } catch (IllegalAccessException error) {
                return null;
            }
        }
        return null;
    }
}
