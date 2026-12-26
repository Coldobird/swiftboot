package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.tree.*;

/** Runs {@link ReadsClosure} before the JDK's propagation loop, which then has nothing left to do. */
final class ModuleResolverPatch implements Agent.Patch {
    static final String HOOK = "swiftboot.reads";

    @Override
    public boolean apply(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals("makeGraph")) {
                return patch(method);
            }
        }
        return false;
    }

    private static boolean patch(MethodNode method) {
        // the loop is the only place with a new ArrayList, followed by g1.values() and g2.get(m2)
        AbstractInsnNode start = null;
        int reads = -1;
        int transitive = -1;
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof TypeInsnNode type && type.getOpcode() == NEW && type.desc.equals("java/util/ArrayList")) {
                start = insn;
            } else if (start != null && insn instanceof MethodInsnNode call && call.owner.equals("java/util/Map")) {
                if (call.name.equals("values") && reads < 0 && insn.getPrevious() instanceof VarInsnNode map) {
                    reads = map.var;
                } else if (call.name.equals("get") && transitive < 0 && insn.getPrevious().getPrevious() instanceof VarInsnNode map) {
                    transitive = map.var;
                }
            }
        }
        if (start == null || reads < 0 || transitive < 0) {
            return false;
        }
        LabelNode skip = new LabelNode();
        InsnList code = new InsnList();
        code.add(new MethodInsnNode(INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;"));
        code.add(new LdcInsnNode(HOOK));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, "java/util/Properties", "containsKey", "(Ljava/lang/Object;)Z"));
        code.add(new JumpInsnNode(IFEQ, skip));
        code.add(HookCode.push(HOOK, "java/util/function/BiConsumer"));
        code.add(new VarInsnNode(ALOAD, reads));
        code.add(new VarInsnNode(ALOAD, transitive));
        code.add(new MethodInsnNode(INVOKEINTERFACE, "java/util/function/BiConsumer", "accept", "(Ljava/lang/Object;Ljava/lang/Object;)V"));
        code.add(new TypeInsnNode(NEW, "java/util/HashMap"));
        code.add(new InsnNode(DUP));
        code.add(new MethodInsnNode(INVOKESPECIAL, "java/util/HashMap", "<init>", "()V"));
        code.add(new VarInsnNode(ASTORE, transitive));
        code.add(skip);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        method.instructions.insertBefore(start, code);
        return true;
    }
}
