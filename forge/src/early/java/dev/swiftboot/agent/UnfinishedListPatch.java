package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.tree.*;

/**
 * Forge adds a new listener list to the list of all lists while it is still empty. If another thread unregisters a listener
 * then, the game crashes. Spark does that when a world closes.
 */
final class UnfinishedListPatch implements Patch {
    private static final String LISTS = "[Lnet/minecraftforge/eventbus/ListenerList$ListenerListInst;";

    @Override
    public boolean apply(ClassNode node) {
        MethodNode unregister = HookCode.method(node, "unregister", "(ILnet/minecraftforge/eventbus/api/IEventListener;)V");
        if (unregister == null || node.fields.stream().noneMatch(field -> field.name.equals("lists") && field.desc.equals(LISTS))) {
            return false;
        }
        LabelNode hasRoom = new LabelNode();
        InsnList code = new InsnList();
        code.add(new VarInsnNode(ILOAD, 1));
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(new FieldInsnNode(GETFIELD, node.name, "lists", LISTS));
        code.add(new InsnNode(ARRAYLENGTH));
        code.add(new JumpInsnNode(IF_ICMPLT, hasRoom));
        code.add(new InsnNode(RETURN));
        code.add(hasRoom);
        code.add(new FrameNode(F_SAME, 0, null, 0, null));
        unregister.instructions.insert(code);
        unregister.maxStack = Math.max(unregister.maxStack, 2);
        return true;
    }
}
