package dev.swiftboot.agent;

import org.objectweb.asm.tree.*;

/** SecureJarHandler asks every mod for each resource. Only ask the ones that have the folder. */
final class ResourceIndexPatch implements Agent.Patch {
    @Override
    public boolean apply(ClassNode node) {
        MethodNode method = HookCode.method(node, "findResourceList", "(Ljava/lang/String;)Ljava/util/List;");
        if (method == null || !Hooks.isRegistered(Hooks.RESOURCE_INDEX)) {
            return false;
        }
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof MethodInsnNode call && call.owner.equals("java/util/Map") && call.name.equals("values")) {
                method.instructions.insert(insn, HookCode.replace(Hooks.RESOURCE_INDEX, 1, "java/util/Collection"));
                return true;
            }
        }
        return false;
    }
}
