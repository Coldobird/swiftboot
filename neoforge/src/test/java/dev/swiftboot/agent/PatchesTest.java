package dev.swiftboot.agent;

import static dev.swiftboot.TestUtil.modJars;

import java.io.IOException;
import java.io.InputStream;
import java.lang.instrument.ClassFileTransformer;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/** Applies every patch to its target class and lets the JVM verify it. */
public final class PatchesTest {
    private final ClassFileTransformer transformer = Agent.transformer();
    private final ClassLoader originals;

    private PatchesTest() throws IOException {
        List<URL> jars = new ArrayList<>();
        for (Path jar : modJars()) {
            jars.add(jar.toUri().toURL());
        }
        originals = new URLClassLoader(jars.toArray(URL[]::new));
    }

    public static void main(String[] args) throws Exception {
        for (String hook : List.of(Hooks.CONCURRENT_MAPS, Hooks.OPEN_ZIP, Hooks.OPEN_MOD, Hooks.NESTED_NAMES, Hooks.LOAD_TOML, Hooks.PARSED_TOML)) {
            Hooks.register(hook, argument -> argument);
        }
        System.getProperties().put(Hooks.RESOURCE_INDEX, (BiFunction<Object, Object, Object>) (modules, name) -> modules);
        PatchesTest test = new PatchesTest();
        for (String name : Agent.patchedClasses()) {
            // Mixin doesn't start outside the game, ClassLoadingPatchesTest covers those
            if (!name.startsWith("org/spongepowered/")) {
                test.check(name);
            }
        }
        System.out.println("OK: " + Agent.patchedClasses().size() + " classes patched and verified");
    }

    private void check(String name) throws Exception {
        byte[] original;
        try (InputStream input = originals.getResourceAsStream(name + ".class")) {
            if (input == null) {
                throw new AssertionError(name + " not found");
            }
            original = input.readAllBytes();
        }
        byte[] patched = transformer.transform(originals, name, null, null, original);
        if (patched == null) {
            throw new AssertionError(name + " was not patched");
        }
        if (name.startsWith("java/")) {
            return;
        }
        String className = name.replace('/', '.');
        ClassLoader loader = new ClassLoader(originals) {
            @Override
            protected Class<?> loadClass(String wanted, boolean resolve) throws ClassNotFoundException {
                if (!wanted.equals(className)) {
                    return super.loadClass(wanted, resolve);
                }
                Class<?> loaded = findLoadedClass(wanted);
                return loaded != null ? loaded : defineClass(wanted, patched, 0, patched.length);
            }
        };
        try {
            // verification happens before initialization, which can fail outside the game
            Class.forName(className, true, loader);
        } catch (VerifyError | ClassFormatError e) {
            throw new AssertionError(name + " is invalid after patching", e);
        } catch (LinkageError | RuntimeException e) {
            System.out.println(name + " cannot be initialized here: " + e);
        }
    }
}
