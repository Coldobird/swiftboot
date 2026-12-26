package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import java.util.Map;
import org.objectweb.asm.tree.*;

/**
 * Roxy opens every jar four times to look for a few entries. The jars are still open at that point, so read from
 * those. Jars without the text are skipped the way Roxy skips unreadable ones.
 */
final class RoxyScanPatch implements Agent.Patch {
    // methods that loop over the jars, and the text a jar needs for them to care about it
    private static final Map<String, Wanted> WANTED = Map.of(
        "containsC2meOpenCl", new Wanted("META-INF/services/net.neoforged.neoforgespi.locating.IModFileCandidateLocator", "c2me.opts.accel.opencl"),
        "containsVoxy", new Wanted("fabric.mod.json", "voxy"),
        "scanMods", new Wanted("fabric.mod.json", "jars"));

    private record Wanted(String entry, String text) {
    }

    @Override
    public boolean apply(ClassNode node) {
        if (!Hooks.isRegistered(Hooks.NESTED_NAMES)) {
            return false;
        }
        int patched = 0;
        for (MethodNode method : node.methods) {
            if (method.name.equals("containsForgifiedFabricLoader")) {
                patched += readIndex(method) ? 1 : 0;
            } else if (WANTED.containsKey(method.name)) {
                patched += skipWithout(method, WANTED.get(method.name)) ? 1 : 0;
            }
        }
        return patched > 0;
    }

    private static boolean readIndex(MethodNode method) {
        AbstractInsnNode allocation = null;
        AbstractInsnNode open = null;
        AbstractInsnNode constructor = null;
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof TypeInsnNode type && type.getOpcode() == NEW && type.desc.equals("java/util/zip/ZipInputStream")) {
                allocation = insn;
            } else if (allocation != null && insn instanceof MethodInsnNode call) {
                if (call.owner.equals("java/nio/file/Files") && call.name.equals("newInputStream")) {
                    open = insn;
                } else if (call.owner.equals("java/util/zip/ZipInputStream") && call.name.equals("<init>")) {
                    constructor = insn;
                    break;
                }
            }
        }
        if (open == null || constructor == null || allocation.getNext().getOpcode() != DUP) {
            return false;
        }
        InsnList code = new InsnList();
        code.add(new InsnNode(POP));
        code.add(HookCode.find(Hooks.NESTED_NAMES));
        code.add(new InsnNode(SWAP));
        code.add(HookCode.apply());
        code.add(new TypeInsnNode(CHECKCAST, "java/util/zip/ZipInputStream"));
        method.instructions.insert(open, code);
        method.instructions.remove(open);
        method.instructions.remove(constructor);
        method.instructions.remove(allocation.getNext());
        method.instructions.remove(allocation);
        return true;
    }

    private static boolean skipWithout(MethodNode method, Wanted wanted) {
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() != INVOKESTATIC || !(insn instanceof MethodInsnNode call)
                    || !call.owner.equals("cpw/mods/jarhandling/JarContents") || !call.name.equals("of")
                    || !call.desc.startsWith("(Ljava/nio/file/Path;)")) {
                continue;
            }
            if (!isGuarded(method, insn)) {
                return false;
            }
            int path = method.maxLocals++;
            InsnList code = new InsnList();
            code.add(new VarInsnNode(ASTORE, path));
            code.add(HookCode.find(Hooks.REQUIRE_TEXT));
            code.add(new InsnNode(ICONST_3));
            code.add(new TypeInsnNode(ANEWARRAY, "java/lang/Object"));
            code.add(new InsnNode(DUP));
            code.add(new InsnNode(ICONST_0));
            code.add(new VarInsnNode(ALOAD, path));
            code.add(new InsnNode(AASTORE));
            code.add(new InsnNode(DUP));
            code.add(new InsnNode(ICONST_1));
            code.add(new LdcInsnNode(wanted.entry));
            code.add(new InsnNode(AASTORE));
            code.add(new InsnNode(DUP));
            code.add(new InsnNode(ICONST_2));
            code.add(new LdcInsnNode(wanted.text));
            code.add(new InsnNode(AASTORE));
            code.add(HookCode.apply());
            code.add(new InsnNode(POP));
            code.add(new VarInsnNode(ALOAD, path));
            method.instructions.insertBefore(insn, code);
            return true;
        }
        return false;
    }

    // true if a RuntimeException here makes Roxy continue with the next jar
    private static boolean isGuarded(MethodNode method, AbstractInsnNode insn) {
        int position = method.instructions.indexOf(insn);
        for (TryCatchBlockNode block : method.tryCatchBlocks) {
            if ("java/lang/RuntimeException".equals(block.type)
                    && method.instructions.indexOf(block.start) <= position && position < method.instructions.indexOf(block.end)) {
                return true;
            }
        }
        return false;
    }
}
