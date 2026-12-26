package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.tree.*;

/** FML parses each mods.toml, writes it back out and parses that. Give it the already parsed one. */
final class ModsTomlPatch implements Agent.Patch {
    private static final String FILE_CONFIG = "com/electronwill/nightconfig/core/file/FileConfig";

    @Override
    public boolean apply(ClassNode node) {
        MethodNode parser = HookCode.method(node, "modsTomlParser", "(Lnet/neoforged/neoforgespi/locating/IModFile;)Lnet/neoforged/neoforgespi/language/IModFileInfo;");
        MethodNode copy = HookCode.method(node, "copyConfig",
            "(Lcom/electronwill/nightconfig/core/concurrent/ConcurrentConfig;)Lcom/electronwill/nightconfig/core/UnmodifiableConfig;");
        if (parser == null || copy == null || !Hooks.isRegistered(Hooks.LOAD_TOML) || !Hooks.isRegistered(Hooks.PARSED_TOML)) {
            return false;
        }
        MethodInsnNode load = null;
        for (AbstractInsnNode insn : parser.instructions) {
            if (insn instanceof MethodInsnNode call && call.owner.equals(FILE_CONFIG) && call.name.equals("load") && call.desc.equals("()V")) {
                if (load != null) {
                    return false;
                }
                load = call;
            }
        }
        if (load == null) {
            return false;
        }
        InsnList code = HookCode.find(Hooks.LOAD_TOML);
        code.add(new InsnNode(SWAP));
        code.add(HookCode.apply());
        code.add(new InsnNode(POP));
        parser.instructions.insertBefore(load, code);
        parser.instructions.remove(load);
        HookCode.atStart(copy, Hooks.PARSED_TOML);
        return true;
    }
}
