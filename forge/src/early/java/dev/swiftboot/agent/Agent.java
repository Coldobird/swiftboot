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

/** Patches for classes Mixin can't reach: the JDK module resolver and the mod loader (Forge 47). */
public final class Agent {
    /** {@code Path -> Boolean}, false if the jar is not a Fabric mod */
    public static final String MAY_BE_FABRIC = "swiftboot.mayBeFabric";
    /** {@code Object[]{Jar} -> Set<String>}, packages of the jar, null = let SecureJarHandler scan it */
    public static final String PACKAGES = "swiftboot.packages";
    /** {@code Predicate<Path>}, false if the file is definitely missing */
    public static final String MAY_EXIST = "swiftboot.mayExist";
    private static final String JAR_OPENER = "cpw/mods/niofs/union/UnionFileSystemProvider";
    private static final String DETACH_HOOK = "swiftboot.detach";
    private static final Map<String, List<Patch>> PATCHES = Map.ofEntries(
        Map.entry("java/lang/module/Resolver", List.of(new ModuleResolverPatch(), new ModuleExportsPatch())),
        Map.entry("cpw/mods/jarhandling/impl/Jar", List.of(MethodHookPatch.atStart("getPackages", "()Ljava/util/Set;", PACKAGES))),
        Map.entry("jdk/nio/zipfs/ZipFileSystem", List.of(
            MethodHookPatch.atStart("getInputStream", "(Ljdk/nio/zipfs/ZipFileSystem$Entry;)Ljava/io/InputStream;", Hooks.READ_ENTRY))),
        Map.entry("cpw/mods/cl/ModuleClassLoader", List.of(new ResourceIndexPatch(),
            new MethodHookPatch("readerToClass", "(Ljava/lang/module/ModuleReader;Ljava/lang/module/ModuleReference;Ljava/lang/String;)Ljava/lang/Class;",
                null, Hooks.CLASS_LOADED))),
        Map.entry(JAR_OPENER, List.of(new UnionLockPatch())),
        Map.entry("cpw/mods/niofs/union/UnionFileSystem", List.of(
            new CallHookPatch("openFileSystem", "java/nio/file/FileSystems", "newFileSystem", "(Ljava/nio/file/Path;)Ljava/nio/file/FileSystem;", Hooks.OPEN_ZIP),
            new ExistenceFirstPatch())),
        Map.entry("i18nupdatemod/core/ResourcePackConverter", List.of(new BufferedZipPatch())),
        Map.entry("net/minecraftforge/fml/javafmlmod/FMLModContainer", List.of(new EventTracePatch())),
        Map.entry("net/minecraftforge/eventbus/ListenerList$ListenerListInst", List.of(new ListenerRemovalPatch())),
        Map.entry("net/minecraftforge/fml/loading/moddiscovery/ModFile", List.of(
            new MethodHookPatch("compileContent", "()Lnet/minecraftforge/forgespi/language/ModFileScanData;", Hooks.LOAD_SCAN, Hooks.STORE_SCAN))),
        Map.entry("net/minecraftforge/fml/loading/moddiscovery/BackgroundScanHandler", List.of(
            new MethodHookPatch("waitForScanToComplete", "(Ljava/lang/Runnable;)V", null, Hooks.SCAN_FINISHED))),
        Map.entry("org/sinytra/connector/locator/ConnectorLocator", List.of(new FabricModCheckPatch())),
        Map.entry("org/spongepowered/asm/mixin/transformer/MixinProcessor", List.of(new MixinConfigsPatch())),
        Map.entry("org/spongepowered/asm/launch/MixinLaunchPluginLegacy", List.of(
            MethodHookPatch.atStart("getClassNode", "(Ljava/lang/String;Z)Lorg/objectweb/asm/tree/ClassNode;", Hooks.MIXIN_CLASS),
            MethodHookPatch.atStart("handlesClass", "(Lorg/objectweb/asm/Type;ZLjava/lang/String;)Ljava/util/EnumSet;", Hooks.MIXIN_VOTE))),
        Map.entry("cpw/mods/modlauncher/ClassTransformer", List.of(
            new MethodHookPatch("transform", "([BLjava/lang/String;Ljava/lang/String;)[B", Hooks.TRANSFORM, Hooks.TRANSFORMED))),
        Map.entry("org/spongepowered/asm/util/Bytecode", List.of(new OpcodeNamesPatch())));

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

    static ClassFileTransformer transformer() {
        return new Transformer(PATCHES);
    }

    private record Transformer(Map<String, List<Patch>> all) implements ClassFileTransformer {
        @Override
        public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
            List<Patch> patches = name == null ? null : all.get(name);
            if (patches == null) {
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
