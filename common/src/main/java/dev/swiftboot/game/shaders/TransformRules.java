package dev.swiftboot.game.shaders;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Everything Iris' shader patching depends on besides the program itself. */
final class TransformRules {
    private static final String IRIS = "net.irisshaders.iris.";
    private static final String PACKAGE = IRIS + "pipeline.transform.";
    private static final Set<String> TRANSFORMERS = Set.of("Common", "Compatibility", "CompositeCore", "CompositeDepth", "Composite", "DHGeneric",
        "DHTerrain", "Layout", "SodiumCore", "Sodium", "Texture", "VanillaCore", "Vanilla");
    // only shrinks Iris' own in-memory program cache
    private static final String HARMLESS_MIXINS = "com.bawnorton.dcsharp.";

    private final Map<ClassLoader, Set<String>> patched = new ConcurrentHashMap<>();

    /** Not if another mod patches the transformers, e.g. to add uniforms to chunk shaders. */
    boolean isCacheable(Object parameters) throws ReflectiveOperationException {
        String patch = ((Enum<?>) parameters.getClass().getField("patch").get(parameters)).name();
        for (String name : patched.computeIfAbsent(parameters.getClass().getClassLoader(), TransformRules::findPatched)) {
            if (isUsed(name, patch)) {
                return false;
            }
        }
        return true;
    }

    // the DH and Sodium transformers only run for their own kind of program
    private static boolean isUsed(String transformer, String patch) {
        if (transformer.startsWith("DH")) {
            return patch.startsWith("DH");
        }
        return !transformer.startsWith("Sodium") || patch.equals("SODIUM");
    }

    String settings(Object parameters) throws ReflectiveOperationException {
        ClassLoader loader = parameters.getClass().getClassLoader();
        Object config = Class.forName(IRIS + "Iris", true, loader).getMethod("getIrisConfig").invoke(null);
        Object debug = config.getClass().getMethod("areDebugOptionsEnabled").invoke(config);
        Object world = Class.forName(IRIS + "shaderpack.materialmap.WorldRenderingSettings", true, loader).getField("INSTANCE").get(null);
        return debug + " " + IrisSerializer.serializeSimpleFields(world);
    }

    private static Set<String> findPatched(ClassLoader loader) {
        Set<String> patched = new TreeSet<>();
        check("TransformPatcher", PACKAGE, loader, patched);
        check("EntityPatcher", PACKAGE + "transformer.", loader, patched);
        for (String name : TRANSFORMERS) {
            check(name + "Transformer", PACKAGE + "transformer.", loader, patched);
        }
        return patched;
    }

    private static void check(String name, String folder, ClassLoader loader, Set<String> patched) {
        try {
            // Mixin only lists a class's mixins after it's loaded
            Class.forName(folder + name, false, loader);
        } catch (ClassNotFoundException e) {
            return;
        }
        for (IMixinInfo mixin : Mixins.getMixinsForClass(folder + name)) {
            String mixinClass = mixin.getClassName();
            if (!mixinClass.startsWith("dev.swiftboot.") && !mixinClass.startsWith(HARMLESS_MIXINS)) {
                patched.add(name);
            }
        }
    }
}
