package dev.swiftboot.agent;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;

public final class ClassLoadingPatchesTest {
    public static void main(String[] args) throws Exception {
        ClassLoadingPatchesTest test = new ClassLoadingPatchesTest();
        test.patchedClassesVerify();
        test.opcodeNamesAreUnchanged();
        test.indexFindsTheSameConfigs();
        System.out.println("OK: patched classes verify, opcode names and mixin configs are unchanged");
    }

    private void patchedClassesVerify() throws Exception {
        Map<String, Patch> patches = Map.of("org.spongepowered.asm.mixin.transformer.MixinProcessor", new MixinConfigsPatch());
        PatchedClasses loader = new PatchedClasses(patches);
        for (String name : patches.keySet()) {
            loader.verify(name);
        }
    }

    private void opcodeNamesAreUnchanged() throws Exception {
        String name = "org.spongepowered.asm.util.Bytecode";
        Class<?> original = Class.forName(name);
        Class<?> patched = Class.forName(name, true, new PatchedClasses(Map.of(name, new OpcodeNamesPatch())));
        for (int opcode = -5; opcode < 300; opcode++) {
            expect(name(original, opcode, "UNINITIALIZED_THIS", 1), name(patched, opcode, "UNINITIALIZED_THIS", 1), "opcode " + opcode);
            expect(name(original, opcode, "H_GETFIELD", 1), name(patched, opcode, "H_GETFIELD", 1), "handle " + opcode);
            expect(name(original, opcode, "H_INVOKEINTERFACE", -1), name(patched, opcode, "H_INVOKEINTERFACE", -1), "frame " + opcode);
        }
    }

    private static Object name(Class<?> bytecode, int opcode, String start, int min) throws Exception {
        Method method = bytecode.getDeclaredMethod("getOpcodeName", int.class, String.class, int.class);
        method.setAccessible(true);
        return method.invoke(null, opcode, start, min);
    }

    private void indexFindsTheSameConfigs() {
        Random random = new Random(7);
        for (int round = 0; round < 200; round++) {
            List<Object> configs = new ArrayList<>();
            MixinConfigIndex index = new MixinConfigIndex();
            for (int step = 0; step < 3; step++) {
                for (int i = random.nextInt(20); i >= 0; i--) {
                    configs.add(config(random));
                }
                for (int lookup = 0; lookup < 50; lookup++) {
                    String name = className(random);
                    List<Object> expected = configs.stream().map(IMixinConfig.class::cast)
                        .filter(config -> config.getTargets().contains(name) || !config.getMixinPackage().isEmpty() && name.startsWith(config.getMixinPackage()))
                        .map(Object.class::cast).toList();
                    expect(expected, index.relevant(configs, name), name);
                }
            }
        }
    }

    private static Object config(Random random) {
        Set<String> targets = new HashSet<>();
        for (int i = random.nextInt(6); i > 0; i--) {
            targets.add(className(random));
        }
        String mixinPackage = random.nextInt(5) == 0 ? "" : className(random) + ".";
        return Proxy.newProxyInstance(IMixinConfig.class.getClassLoader(), new Class<?>[]{IMixinConfig.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "getTargets" -> targets;
                case "getMixinPackage" -> mixinPackage;
                case "equals" -> proxy == arguments[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> mixinPackage + targets;
            });
    }

    private static String className(Random random) {
        StringBuilder name = new StringBuilder("a");
        for (int i = random.nextInt(4); i > 0; i--) {
            name.append(random.nextInt(4) == 0 ? "" : ".").append((char) ('a' + random.nextInt(2)));
        }
        return name.toString();
    }

    private static void expect(Object expected, Object actual, String what) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(what + ": expected " + expected + " but was " + actual);
        }
    }
}
