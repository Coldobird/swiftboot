package dev.swiftboot.agent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/** Applies the {@link LoaderPatches} to classes Mixin can't reach. */
public final class Agent {

    private Agent() {
    }

    static Set<String> patchedClasses() {
        return LoaderPatches.ALL.keySet();
    }

    static ClassFileTransformer transformer() {
        return new PatchTransformer(LoaderPatches.ALL);
    }

    public static void agentmain(String arguments, Instrumentation instrumentation) {
        // patched classes are in other class loaders, so only JDK types can be used here
        System.getProperties().put(ModuleResolverPatch.HOOK, (BiConsumer<Map<Object, Set<Object>>, Map<Object, Set<Object>>>) ReadsClosure::close);
        Hooks.register(ModuleExportsPatch.HOOK, ExportConflicts::unchecked);
        MixinConfigIndex mixins = new MixinConfigIndex();
        System.getProperties().put(MixinConfigsPatch.HOOK, (BiFunction<List<?>, String, List<?>>) mixins::relevant);
        System.getProperties().put(Hooks.NO_MIXINS, (Predicate<String>) mixins::isUnaffected);
        LoaderPatches.registerHooks();
        ClassFileTransformer transformer = transformer();
        instrumentation.addTransformer(transformer, true);
        // an attached transformer makes the JVM copy every loaded class, so the game detaches it once the last
        // patched class is loaded
        System.getProperties().put(Hooks.DETACH, (Runnable) () -> instrumentation.removeTransformer(transformer));
        for (Class<?> type : instrumentation.getAllLoadedClasses()) {
            if (patchedClasses().contains(type.getName().replace('.', '/'))) {
                try {
                    instrumentation.retransformClasses(type);
                } catch (Throwable error) {
                    System.err.println("[Swiftboot] Could not patch loaded " + type.getName() + ": " + error);
                }
            }
        }
    }

    // -javaagent entry, runs before the mod loader. agentmain still gets called later.
    public static void beforeModLoader(Instrumentation instrumentation) {
        ClassFileTransformer transformer = new PatchTransformer(Map.of(LoaderPatches.JAR_OPENER, LoaderPatches.ALL.get(LoaderPatches.JAR_OPENER)));
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(Class.forName(LoaderPatches.JAR_OPENER.replace('/', '.'), false, ClassLoader.getSystemClassLoader()));
        } catch (Throwable error) {
            System.err.println("[Swiftboot] Could not enable parallel jar opening: " + error);
        } finally {
            instrumentation.removeTransformer(transformer);
        }
    }
}
