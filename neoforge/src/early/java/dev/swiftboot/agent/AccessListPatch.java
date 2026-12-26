package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.tree.*;

/**
 * For each access transformer file NeoForge copies all previous entries (twice) and collects their classes again.
 * Append to the list instead.
 */
final class AccessListPatch implements Agent.Patch {
    static final String HOOK = "swiftboot.accessTargets";
    private static final String ENTRIES = "accessTransformers";
    private static final String CLASSES = "targetedClassCache";
    private static final String BI_FUNCTION = "java/util/function/BiFunction";

    @Override
    public boolean apply(ClassNode node) {
        MethodNode method = HookCode.method(node, "loadAT", "(Lorg/antlr/v4/runtime/CharStream;)V");
        if (method == null) {
            return false;
        }
        List<AbstractInsnNode> code = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() >= 0) {
                code.add(insn);
            }
        }
        int copy = find(code, 0, "java/util/HashMap", "<init>");
        int clear = find(code, copy, "java/util/Map", "clear");
        int fill = find(code, clear, "java/util/Map", "putAll");
        int entries = find(code, 0, "net/neoforged/accesstransformer/parser/AccessTransformVisitor", "getAccessTransformers");
        int classes = find(code, fill, "java/util/Map", "keySet");
        int stored = classes + 7;
        if (copy < 4 || clear != copy + 26 || fill != clear + 4 || entries != copy + 4 || classes != fill + 4 || stored >= code.size()
            || !isField(code.get(copy - 1), GETFIELD, ENTRIES) || code.get(copy - 4).getOpcode() != NEW
            || !isField(code.get(stored), PUTFIELD, CLASSES)) {
            return false;
        }
        AbstractInsnNode visitor = code.get(entries - 1).clone(null);
        AbstractInsnNode newEntries = code.get(entries).clone(null);
        // new HashMap<>(entries) -> entries
        method.instructions.remove(code.get(copy - 4));
        method.instructions.remove(code.get(copy - 3));
        method.instructions.set(code.get(copy), new TypeInsnNode(CHECKCAST, "java/util/HashMap"));
        for (int i = clear - 2; i < stored; i++) {
            if (i != classes - 3) {
                method.instructions.remove(code.get(i));
            }
        }
        InsnList added = HookCode.push(HOOK, BI_FUNCTION);
        added.add(new VarInsnNode(ALOAD, 0));
        added.add(new FieldInsnNode(GETFIELD, node.name, CLASSES, "Ljava/util/Set;"));
        added.add(visitor);
        added.add(newEntries);
        added.add(new MethodInsnNode(INVOKEINTERFACE, BI_FUNCTION, "apply", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true));
        added.add(new TypeInsnNode(CHECKCAST, "java/util/Set"));
        method.instructions.insertBefore(code.get(stored), added);
        return true;
    }

    private static int find(List<AbstractInsnNode> code, int from, String owner, String name) {
        for (int i = Math.max(from, 0); i < code.size(); i++) {
            if (code.get(i) instanceof MethodInsnNode call && call.owner.equals(owner) && call.name.equals(name)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isField(AbstractInsnNode insn, int opcode, String name) {
        return insn.getOpcode() == opcode && ((FieldInsnNode) insn).name.equals(name);
    }
}
