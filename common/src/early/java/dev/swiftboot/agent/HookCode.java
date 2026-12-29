package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

final class HookCode {
    private static final String FUNCTION = "java/util/function/Function";

    private HookCode() {
    }

    /** Pushes the hook, or an identity function if it isn't registered. */
    static InsnList find(String hook) {
        InsnList code = new InsnList();
        code.add(new MethodInsnNode(INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;"));
        code.add(new LdcInsnNode(hook));
        code.add(new MethodInsnNode(INVOKESTATIC, FUNCTION, "identity", "()L" + FUNCTION + ";", true));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, "java/util/Properties", "getOrDefault",
            "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
        code.add(new TypeInsnNode(CHECKCAST, FUNCTION));
        return code;
    }

    /** Pushes a hook of any other JDK type. It must be registered before patching. */
    static InsnList push(String hook, String type) {
        InsnList code = property(hook);
        code.add(new TypeInsnNode(CHECKCAST, type));
        return code;
    }

    /** Replaces the object on the stack with what the hook, a BiFunction, returns for it and a local variable. */
    static InsnList replace(String hook, int local, String type) {
        InsnList code = push(hook, "java/util/function/BiFunction");
        code.add(new InsnNode(SWAP));
        code.add(new VarInsnNode(ALOAD, local));
        code.add(new MethodInsnNode(INVOKEINTERFACE, "java/util/function/BiFunction", "apply",
            "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
        code.add(new TypeInsnNode(CHECKCAST, type));
        return code;
    }

    // null at runtime if the hook isn't registered
    private static InsnList property(String hook) {
        InsnList code = new InsnList();
        code.add(new MethodInsnNode(INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;"));
        code.add(new LdcInsnNode(hook));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, "java/util/Properties", "get", "(Ljava/lang/Object;)Ljava/lang/Object;"));
        return code;
    }

    static MethodInsnNode apply() {
        return new MethodInsnNode(INVOKEINTERFACE, FUNCTION, "apply", "(Ljava/lang/Object;)Ljava/lang/Object;", true);
    }

    /**
     * Calls the hook with all arguments (after {@code this}, if any) at the start of the method. If the method
     * returns an object, a non-null result is returned and the original body is skipped.
     */
    static void atStart(MethodNode method, String hook) {
        int hookResult = method.maxLocals++;
        LabelNode proceed = new LabelNode();
        Type result = Type.getReturnType(method.desc);
        InsnList code = property(hook);
        code.add(new VarInsnNode(ASTORE, hookResult));
        code.add(new VarInsnNode(ALOAD, hookResult));
        code.add(new JumpInsnNode(IFNULL, proceed));
        code.add(new VarInsnNode(ALOAD, hookResult));
        code.add(new TypeInsnNode(CHECKCAST, FUNCTION));
        code.add(arguments(method, -1));
        code.add(apply());
        if (result.getSort() == Type.OBJECT || result.getSort() == Type.ARRAY) {
            code.add(new VarInsnNode(ASTORE, hookResult));
            code.add(new VarInsnNode(ALOAD, hookResult));
            code.add(new JumpInsnNode(IFNULL, proceed));
            code.add(new VarInsnNode(ALOAD, hookResult));
            code.add(new TypeInsnNode(CHECKCAST, result.getInternalName()));
            code.add(new InsnNode(ARETURN));
        } else {
            code.add(new InsnNode(POP));
        }
        code.add(proceed);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        method.instructions.insert(code);
    }

    /** Calls the hook on every return, with all arguments and the result if it's an object. */
    static void atEnd(MethodNode method, String hook) {
        int result = method.maxLocals++;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() < IRETURN || insn.getOpcode() > RETURN) {
                continue;
            }
            boolean object = insn.getOpcode() == ARETURN;
            InsnList code = new InsnList();
            if (object) {
                code.add(new VarInsnNode(ASTORE, result));
            }
            code.add(find(hook));
            code.add(arguments(method, object ? result : -1));
            code.add(apply());
            code.add(new InsnNode(POP));
            if (object) {
                code.add(new VarInsnNode(ALOAD, result));
            }
            method.instructions.insertBefore(insn, code);
        }
    }

    private static InsnList arguments(MethodNode method, int result) {
        boolean instance = (method.access & ACC_STATIC) == 0;
        Type[] types = Type.getArgumentTypes(method.desc);
        InsnList code = new InsnList();
        code.add(new IntInsnNode(BIPUSH, types.length + (instance ? 1 : 0) + (result >= 0 ? 1 : 0)));
        code.add(new TypeInsnNode(ANEWARRAY, "java/lang/Object"));
        int index = 0;
        int local = 0;
        if (instance) {
            store(code, index++, new VarInsnNode(ALOAD, local++), null);
        }
        for (Type type : types) {
            store(code, index++, new VarInsnNode(type.getOpcode(ILOAD), local), type);
            local += type.getSize();
        }
        if (result >= 0) {
            store(code, index, new VarInsnNode(ALOAD, result), null);
        }
        return code;
    }

    private static void store(InsnList code, int index, VarInsnNode value, Type type) {
        code.add(new InsnNode(DUP));
        code.add(new IntInsnNode(BIPUSH, index));
        code.add(value);
        if (type != null && type.getSort() == Type.INT) {
            code.add(new MethodInsnNode(INVOKESTATIC, "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;"));
        } else if (type != null && type.getSort() == Type.BOOLEAN) {
            code.add(new MethodInsnNode(INVOKESTATIC, "java/lang/Boolean", "valueOf", "(Z)Ljava/lang/Boolean;"));
        } else if (type != null && type.getSort() < Type.ARRAY) {
            throw new IllegalArgumentException("unsupported argument type " + type);
        }
        code.add(new InsnNode(AASTORE));
    }

    static MethodNode method(ClassNode node, String name, String desc) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return method;
            }
        }
        return null;
    }

    static boolean hasField(ClassNode node, String name, String desc) {
        return node.fields.stream().anyMatch(field -> field.name.equals(name) && field.desc.equals(desc));
    }
}
