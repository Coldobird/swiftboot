package dev.swiftboot.agent;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.tree.*;

/** I18nUpdateMod rebuilds its resource pack every launch and writes each zip field to disk separately. */
final class BufferedZipPatch implements Agent.Patch {
    private static final String BUFFER = "java/io/BufferedOutputStream";

    @Override
    public boolean apply(ClassNode node) {
        boolean found = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (opensZip(insn)) {
                    InsnList code = new InsnList();
                    code.add(new TypeInsnNode(NEW, BUFFER));
                    code.add(new InsnNode(DUP_X1));
                    code.add(new InsnNode(SWAP));
                    code.add(new MethodInsnNode(INVOKESPECIAL, BUFFER, "<init>", "(Ljava/io/OutputStream;)V"));
                    method.instructions.insert(insn, code);
                    found = true;
                }
            }
        }
        return found;
    }

    // only streams passed straight to a ZipOutputStream, since closing that also flushes the buffer
    private static boolean opensZip(AbstractInsnNode insn) {
        if (!(insn instanceof MethodInsnNode call && call.owner.equals("java/nio/file/Files") && call.name.equals("newOutputStream"))) {
            return false;
        }
        for (AbstractInsnNode next = insn.getNext(); next != null; next = next.getNext()) {
            if (next instanceof MethodInsnNode user) {
                return user.owner.equals("java/util/zip/ZipOutputStream") && user.name.equals("<init>");
            }
        }
        return false;
    }
}
