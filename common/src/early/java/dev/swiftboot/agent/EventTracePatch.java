package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.POP;
import static org.objectweb.asm.Opcodes.POP2;

import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The loader logs two trace messages per event and mod, 100k+ in a big pack. The log config formats them before
 * throwing them away.
 */
final class EventTracePatch implements Agent.Patch {
    @Override
    public boolean apply(ClassNode node) {
        boolean found = false;
        for (MethodNode method : node.methods) {
            if (method.name.equals("acceptEvent")) {
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn instanceof MethodInsnNode call && isTrace(call)) {
                        drop(method, call);
                        found = true;
                    }
                }
            }
        }
        return found;
    }

    private static boolean isTrace(MethodInsnNode call) {
        return call.name.equals("trace") && call.owner.endsWith("/Logger") && call.desc.endsWith(")V");
    }

    // pops the arguments and the logger instead of calling it
    private static void drop(MethodNode method, MethodInsnNode call) {
        Type[] arguments = Type.getArgumentTypes(call.desc);
        for (int i = arguments.length - 1; i >= 0; i--) {
            method.instructions.insertBefore(call, new InsnNode(arguments[i].getSize() == 2 ? POP2 : POP));
        }
        method.instructions.set(call, new InsnNode(POP));
    }
}
