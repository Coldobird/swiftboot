package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.tree.*;

/**
 * Unregistering a listener makes Forge search the lists of every event, with a stream for each. Registrate mods
 * unregister thousands at the end of loading. Same search with a plain loop, like EventBus 6.2+ does.
 */
final class ListenerRemovalPatch implements Agent.Patch {
    private static final String LISTS = "java/util/ArrayList";
    private static final String LOCK = "java/util/concurrent/Semaphore";

    @Override
    public boolean apply(ClassNode node) {
        MethodNode remove = HookCode.method(node, "unregister", "(Lnet/minecraftforge/eventbus/api/IEventListener;)V");
        if (remove != null && hasField(node, "priorities", "[L" + LISTS + ";")) {
            return true;
        }
        MethodNode rebuild = HookCode.method(node, "forceRebuild", "()V");
        if (remove == null || rebuild == null || !usesStream(remove)
            || !hasField(node, "priorities", "L" + LISTS + ";") || !hasField(node, "writeLock", "L" + LOCK + ";")) {
            return false;
        }
        int index = 2;
        LabelNode next = new LabelNode();
        LabelNode unchanged = new LabelNode();
        LabelNode done = new LabelNode();
        InsnList code = new InsnList();
        code.add(returnIfEmpty(node, index));
        code.add(field(node, "writeLock", LOCK));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, LOCK, "acquireUninterruptibly", "()V"));
        code.add(new InsnNode(ICONST_0));
        code.add(new VarInsnNode(ISTORE, index));
        code.add(next);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        code.add(new VarInsnNode(ILOAD, index));
        code.add(field(node, "priorities", LISTS));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, LISTS, "size", "()I"));
        code.add(new JumpInsnNode(IF_ICMPGE, done));
        code.add(field(node, "priorities", LISTS));
        code.add(new VarInsnNode(ILOAD, index));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, LISTS, "get", "(I)Ljava/lang/Object;"));
        code.add(new TypeInsnNode(CHECKCAST, LISTS));
        code.add(new VarInsnNode(ALOAD, 1));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, LISTS, "remove", "(Ljava/lang/Object;)Z"));
        code.add(new JumpInsnNode(IFEQ, unchanged));
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, node.name, "forceRebuild", "()V"));
        code.add(unchanged);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        code.add(new IincInsnNode(index, 1));
        code.add(new JumpInsnNode(GOTO, next));
        code.add(done);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        code.add(field(node, "writeLock", LOCK));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, LOCK, "release", "()V"));
        code.add(new InsnNode(RETURN));
        remove.instructions = code;
        remove.tryCatchBlocks.clear();
        remove.localVariables = null;
        remove.maxLocals = index + 1;
        return true;
    }

    // Skips the lock if the list is empty, which it almost always is. Safe because a listener is only visible to
    // other threads after it was added, so its own list can't look empty here.
    private static InsnList returnIfEmpty(ClassNode node, int index) {
        LabelNode next = new LabelNode();
        LabelNode finished = new LabelNode();
        LabelNode search = new LabelNode();
        InsnList code = new InsnList();
        code.add(new InsnNode(ICONST_0));
        code.add(new VarInsnNode(ISTORE, index));
        code.add(next);
        code.add(new FrameNode(F_APPEND, 1, new Object[]{INTEGER}, 0, null));
        code.add(new VarInsnNode(ILOAD, index));
        code.add(field(node, "priorities", LISTS));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, LISTS, "size", "()I"));
        code.add(new JumpInsnNode(IF_ICMPGE, finished));
        code.add(field(node, "priorities", LISTS));
        code.add(new VarInsnNode(ILOAD, index));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, LISTS, "get", "(I)Ljava/lang/Object;"));
        code.add(new TypeInsnNode(CHECKCAST, LISTS));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, LISTS, "isEmpty", "()Z"));
        code.add(new JumpInsnNode(IFEQ, search));
        code.add(new IincInsnNode(index, 1));
        code.add(new JumpInsnNode(GOTO, next));
        code.add(finished);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        code.add(new InsnNode(RETURN));
        code.add(search);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        return code;
    }

    private static InsnList field(ClassNode node, String name, String type) {
        InsnList code = new InsnList();
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(new FieldInsnNode(GETFIELD, node.name, name, "L" + type + ";"));
        return code;
    }

    private static boolean hasField(ClassNode node, String name, String descriptor) {
        return node.fields.stream().anyMatch(field -> field.name.equals(name) && field.desc.equals(descriptor));
    }

    private static boolean usesStream(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode call && call.name.equals("stream")) {
                return true;
            }
        }
        return false;
    }
}
