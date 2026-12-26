package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.ALOAD;
import static org.objectweb.asm.Opcodes.GETFIELD;
import static org.objectweb.asm.Opcodes.INVOKEINTERFACE;
import static org.objectweb.asm.Opcodes.INVOKESTATIC;
import static org.objectweb.asm.Opcodes.INVOKEVIRTUAL;
import static org.objectweb.asm.Opcodes.PUTFIELD;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The event bus copies its whole listener map for every method a mod registers, just for a lock-free lookup. Look in
 * the synchronized main map while registering instead. Other readers still use the copy.
 */
final class ListenerMapPatch implements Agent.Patch {
    private static final String TARGET = "net/neoforged/bus/LockHelper";
    private static final String MAIN_MAP = "backingMap";
    private static final String MAP = "java/util/Map";

    @Override
    public boolean apply(ClassNode node) {
        MethodNode constructor = HookCode.method(node, "<init>", "(Ljava/util/function/IntFunction;)V");
        MethodNode add = HookCode.method(node, "computeIfAbsent",
            "(Ljava/lang/Object;Ljava/util/function/Function;Ljava/util/function/Function;)Ljava/lang/Object;");
        AbstractInsnNode store = constructor == null ? null : find(constructor, PUTFIELD, MAIN_MAP);
        AbstractInsnNode lookup = add == null ? null : find(add, INVOKEVIRTUAL, "get");
        if (store == null || lookup == null || !loads(lookup.getPrevious(), 1) || !loads(lookup.getPrevious().getPrevious(), 0)) {
            return false;
        }
        constructor.instructions.insertBefore(store,
            new MethodInsnNode(INVOKESTATIC, "java/util/Collections", "synchronizedMap", "(L" + MAP + ";)L" + MAP + ";"));
        add.instructions.insertBefore(lookup.getPrevious(), new FieldInsnNode(GETFIELD, TARGET, MAIN_MAP, "L" + MAP + ";"));
        add.instructions.set(lookup, new MethodInsnNode(INVOKEINTERFACE, MAP, "get", "(Ljava/lang/Object;)Ljava/lang/Object;", true));
        return true;
    }

    private static boolean loads(AbstractInsnNode insn, int local) {
        return insn instanceof VarInsnNode load && load.getOpcode() == ALOAD && load.var == local;
    }

    // the only instruction with this opcode that uses the named member, else null
    private static AbstractInsnNode find(MethodNode method, int opcode, String name) {
        AbstractInsnNode found = null;
        for (AbstractInsnNode insn : method.instructions) {
            boolean matches = insn.getOpcode() == opcode
                && (insn instanceof FieldInsnNode field && field.owner.equals(TARGET) && field.name.equals(name)
                || insn instanceof MethodInsnNode call && call.owner.equals(TARGET) && call.name.equals(name));
            if (matches && found != null) {
                return null;
            }
            found = matches ? insn : found;
        }
        return found;
    }
}
