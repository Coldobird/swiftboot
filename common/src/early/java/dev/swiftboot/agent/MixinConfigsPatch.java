package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.tree.*;

/** Mixin asks every config about every loaded class. Only ask the ones {@link MixinConfigIndex} returns. */
final class MixinConfigsPatch implements Agent.Patch {
    static final String HOOK = "swiftboot.mixinConfigs";

    @Override
    public boolean apply(ClassNode node) {
        int patched = 0;
        for (MethodNode method : node.methods) {
            if (method.name.equals("applyMixins") || method.name.equals("couldTransformClass")) {
                patched += patch(method);
            }
        }
        return patched > 0;
    }

    private static int patch(MethodNode method) {
        int patched = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof FieldInsnNode field && field.getOpcode() == GETFIELD
                && field.name.equals("configs") && field.desc.equals("Ljava/util/List;")) {
                method.instructions.insert(insn, HookCode.replace(HOOK, 2, "java/util/List"));
                patched++;
            }
        }
        return patched;
    }
}
