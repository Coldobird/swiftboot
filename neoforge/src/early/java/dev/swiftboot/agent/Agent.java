package dev.swiftboot.agent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** Patches for classes Mixin can't reach: the JDK module resolver, the mod loader and other mods' loader services. */
public final class Agent {
    private static final String JAR_CONTENTS = "Lcpw/mods/jarhandling/JarContents;";
    // must be patched before first use, existing maps would stay unsynchronized
    private static final String LISTENER_MAP = "net/neoforged/bus/LockHelper";
    private static final String JAR_OPENER = "cpw/mods/niofs/union/UnionFileSystemProvider";
    // same string in the game mod, which can't see this class
    private static final String DETACH_HOOK = "swiftboot.detach";
    private static final Map<String, List<Patch>> PATCHES = Map.ofEntries(
        Map.entry("java/lang/module/Resolver", List.of(new ModuleResolverPatch(), new ModuleExportsPatch())),
        Map.entry("jdk/nio/zipfs/ZipFileSystem", List.of(
            MethodHookPatch.atStart("getInputStream", "(Ljdk/nio/zipfs/ZipFileSystem$Entry;)Ljava/io/InputStream;", Hooks.READ_ENTRY))),
        Map.entry("cpw/mods/cl/ModuleClassLoader", List.of(new ResourceIndexPatch(),
            new MethodHookPatch("readerToClass", "(Ljava/lang/module/ModuleReader;Ljava/lang/module/ModuleReference;Ljava/lang/String;)Ljava/lang/Class;",
                null, Hooks.CLASS_LOADED))),
        Map.entry(JAR_OPENER, List.of(new UnionLockPatch())),
        Map.entry("cpw/mods/niofs/union/UnionFileSystem", List.of(
            new CallHookPatch("openFileSystem", "java/nio/file/FileSystems", "newFileSystem", "(Ljava/nio/file/Path;)Ljava/nio/file/FileSystem;", Hooks.OPEN_ZIP))),
        Map.entry("net/neoforged/fml/earlydisplay/PerformanceInfo", List.of(new CpuLoadPatch())),
        Map.entry("net/neoforged/fml/ModContainer", List.of(new EventTracePatch())),
        Map.entry("net/neoforged/fml/loading/moddiscovery/locators/ProductionClientProvider", List.of(openMod("findCandidates"))),
        Map.entry("net/neoforged/fml/loading/moddiscovery/ModDiscoverer$DiscoveryPipeline", List.of(openMod("addPath"))),
        Map.entry("net/neoforged/fml/loading/moddiscovery/locators/JarInJarDependencyLocator", List.of(
            new MethodHookPatch("scanMods", "(Ljava/util/List;Lnet/neoforged/neoforgespi/locating/IDiscoveryPipeline;)V", Hooks.NESTED_SCAN_START, Hooks.NESTED_SCAN_END),
            MethodHookPatch.atStart("loadModFileFrom", "(Lnet/neoforged/neoforgespi/locating/IModFile;Ljava/nio/file/Path;"
                + "Lnet/neoforged/neoforgespi/locating/IDiscoveryPipeline;)Ljava/util/Optional;", Hooks.LOAD_NESTED))),
        Map.entry("net/neoforged/fml/loading/CoreModScriptLoader", List.of(
            MethodHookPatch.atStart("loadCoreModScripts", "(Ljava/util/List;)Ljava/util/List;", Hooks.SCRIPTS_START))),
        Map.entry("net/neoforged/fml/loading/moddiscovery/ModFile", List.of(
            new MethodHookPatch("compileContent", "()Lnet/neoforged/neoforgespi/language/ModFileScanData;", Hooks.LOAD_SCAN, Hooks.STORE_SCAN))),
        Map.entry("net/neoforged/fml/loading/modscan/BackgroundScanHandler", List.of(
            new MethodHookPatch("waitForScanToComplete", "(Ljava/lang/Runnable;)V", null, Hooks.SCAN_FINISHED))),
        Map.entry("net/neoforged/fml/loading/moddiscovery/ModFileParser", List.of(new ModsTomlPatch())),
        Map.entry("org/spongepowered/asm/launch/platform/MainAttributes", List.of(
            MethodHookPatch.atStart("getJarAttributes", "(Ljava/io/File;)Ljava/util/jar/Attributes;", Hooks.JAR_ATTRIBUTES))),
        Map.entry("net/neoforged/accesstransformer/parser/AccessTransformerList", List.of(new AccessListPatch())),
        Map.entry("org/spongepowered/asm/mixin/transformer/MixinProcessor", List.of(new MixinConfigsPatch())),
        Map.entry("org/spongepowered/asm/launch/MixinLaunchPluginLegacy", List.of(
            MethodHookPatch.atStart("getClassNode", "(Ljava/lang/String;ZI)Lorg/objectweb/asm/tree/ClassNode;", Hooks.MIXIN_CLASS),
            MethodHookPatch.atStart("handlesClass", "(Lorg/objectweb/asm/Type;ZLjava/lang/String;)Ljava/util/EnumSet;", Hooks.MIXIN_VOTE))),
        Map.entry("cpw/mods/modlauncher/ClassTransformer", List.of(
            new MethodHookPatch("transform", "([BLjava/lang/String;Ljava/lang/String;)[B", Hooks.TRANSFORM, Hooks.TRANSFORMED))),
        Map.entry("org/spongepowered/asm/util/Bytecode", List.of(new OpcodeNamesPatch())),
        Map.entry(LISTENER_MAP, List.of(new ListenerMapPatch())),
        Map.entry("net/rasanovum/roxy/loader/RoxyDependencyLocator", List.of(
            new RoxyScanPatch(),
            new MethodHookPatch("extract", "(" + JAR_CONTENTS + "Ljava/lang/String;)Ljava/nio/file/Path;", Hooks.LOAD_LIBRARY, Hooks.STORE_LIBRARY))),
        Map.entry("net/rasanovum/roxy/loader/RoxyFabricModReader", List.of(
            new MethodHookPatch("patchJar", "(Ljava/nio/file/Path;Lcom/google/gson/JsonObject;)Ljava/nio/file/Path;", Hooks.LOAD_VOXY, Hooks.STORE_VOXY))));

    private Agent() {
    }

    static Set<String> patchedClasses() {
        return PATCHES.keySet();
    }

    /** Returns whether the expected code was found. If not, the class must be left untouched. */
    interface Patch {
        boolean apply(ClassNode node);
    }

    public static void agentmain(String arguments, Instrumentation instrumentation) {
        // patched classes are in other class loaders, so only JDK types can be used here
        System.getProperties().put(ModuleResolverPatch.HOOK, (BiConsumer<Map<Object, Set<Object>>, Map<Object, Set<Object>>>) ReadsClosure::close);
        Hooks.register(ModuleExportsPatch.HOOK, ExportConflicts::unchecked);
        System.getProperties().put(AccessListPatch.HOOK, new AccessTargets());
        System.getProperties().put(CpuLoadPatch.HOOK, new CpuLoadPatch.CpuLoad());
        MixinConfigIndex mixins = new MixinConfigIndex();
        System.getProperties().put(MixinConfigsPatch.HOOK, (BiFunction<List<?>, String, List<?>>) mixins::relevant);
        System.getProperties().put(Hooks.NO_MIXINS, (Predicate<String>) mixins::isUnaffected);
        ClassFileTransformer transformer = transformer();
        instrumentation.addTransformer(transformer, true);
        // an attached transformer makes the JVM copy every loaded class, so the game detaches it once the last
        // patched class is loaded
        System.getProperties().put(DETACH_HOOK, (Runnable) () -> instrumentation.removeTransformer(transformer));
        for (Class<?> type : instrumentation.getAllLoadedClasses()) {
            if (PATCHES.containsKey(type.getName().replace('.', '/'))) {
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
        ClassFileTransformer transformer = new Transformer(Map.of(JAR_OPENER, PATCHES.get(JAR_OPENER)));
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(Class.forName(JAR_OPENER.replace('/', '.'), false, ClassLoader.getSystemClassLoader()));
        } catch (Throwable error) {
            System.err.println("[Swiftboot] Could not enable parallel jar opening: " + error);
        } finally {
            instrumentation.removeTransformer(transformer);
        }
    }

    private static Patch openMod(String method) {
        return new CallHookPatch(method, "cpw/mods/jarhandling/JarContents", "of", "(Ljava/util/Collection;)" + JAR_CONTENTS, Hooks.OPEN_MOD);
    }

    static ClassFileTransformer transformer() {
        return new Transformer(PATCHES);
    }

    private record Transformer(Map<String, List<Patch>> all) implements ClassFileTransformer {
        @Override
        public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
            List<Patch> patches = name == null ? null : all.get(name);
            if (patches == null || redefined != null && name.equals(LISTENER_MAP)) {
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
}
