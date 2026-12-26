package dev.swiftboot.agent;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

record PatchTransformer(Map<String, List<Patch>> all) implements ClassFileTransformer {
    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
        List<Patch> patches = name == null ? null : all.get(name);
        if (patches == null || redefined != null && LoaderPatches.ONLY_BEFORE_FIRST_USE.contains(name)) {
            return null;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int applied = 0;
            for (Patch patch : patches) {
                if (patch.apply(node)) {
                    applied++;
                } else {
                    Console.print("Skipped a patch of " + name + ": code differs from the version it was made for");
                }
            }
            if (applied == 0) {
                return null;
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            Console.print("Patched " + name);
            return writer.toByteArray();
        } catch (Throwable error) {
            Console.print("Could not patch " + name + ": " + error);
            return null;
        }
    }
}
