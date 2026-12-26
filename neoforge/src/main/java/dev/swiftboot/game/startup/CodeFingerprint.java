package dev.swiftboot.game.startup;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceMethodVisitor;

/** Checks that another mod still has the exact code a patch was written for. */
public final class CodeFingerprint {
    private CodeFingerprint() {
    }

    public static int of(ClassLoader loader, List<String> methods) throws IOException {
        StringBuilder code = new StringBuilder();
        for (String entry : methods) {
            int dot = entry.lastIndexOf('.');
            ClassNode node = read(loader, entry.substring(0, dot) + ".class");
            for (MethodNode method : node.methods) {
                if (method.name.equals(entry.substring(dot + 1))) {
                    Textifier text = new Textifier(Opcodes.ASM9) {
                    };
                    method.accept(new TraceMethodVisitor(text));
                    code.append(method.name).append(method.desc).append(text.getText());
                }
            }
        }
        return code.toString().hashCode();
    }

    private static ClassNode read(ClassLoader loader, String resource) throws IOException {
        try (InputStream stream = loader.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IOException(resource + " not found");
            }
            ClassNode node = new ClassNode();
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }
}
