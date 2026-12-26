package dev.swiftboot.agent;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** Redefines classes from the test classpath, some of them patched, so both versions can run side by side. */
final class PatchedClasses extends ClassLoader {
    private final Map<String, Agent.Patch> patches;

    PatchedClasses(Map<String, Agent.Patch> patches) {
        super(PatchedClasses.class.getClassLoader());
        this.patches = patches;
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        Agent.Patch patch = patches.get(name);
        if (patch == null) {
            return super.loadClass(name, resolve);
        }
        Class<?> loaded = findLoadedClass(name);
        if (loaded != null) {
            return loaded;
        }
        try (InputStream stream = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
            ClassNode node = new ClassNode();
            new ClassReader(stream).accept(node, 0);
            if (!patch.apply(node)) {
                throw new AssertionError("patch does not fit " + name);
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            byte[] bytes = writer.toByteArray();
            return defineClass(name, bytes, 0, bytes.length);
        } catch (IOException error) {
            throw new ClassNotFoundException(name, error);
        }
    }

    void verify(String name) throws ClassNotFoundException {
        try {
            Class.forName(name, true, this);
        } catch (VerifyError error) {
            throw new AssertionError("invalid patch of " + name, error);
        } catch (Error error) {
            // verified, but the static initializer needs a running game
        }
    }
}
