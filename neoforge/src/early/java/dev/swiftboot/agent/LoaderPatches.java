package dev.swiftboot.agent;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** What the agent patches on NeoForge: the JDK module resolver, the mod loader and other mods' loader services. */
final class LoaderPatches {
    static final String JAR_OPENER = "cpw/mods/niofs/union/UnionFileSystemProvider";
    private static final String JAR_CONTENTS = "Lcpw/mods/jarhandling/JarContents;";
    private static final String LISTENER_MAP = "net/neoforged/bus/LockHelper";
    // existing listener maps would stay unsynchronized
    static final Set<String> ONLY_BEFORE_FIRST_USE = Set.of(LISTENER_MAP);
    static final Map<String, List<Patch>> ALL = Map.ofEntries(
        Map.entry("java/lang/module/Resolver", List.of(new ModuleResolverPatch(), new ModuleExportsPatch())),
        Map.entry("jdk/nio/zipfs/ZipFileSystem", List.of(
            MethodHookPatch.atStart("getInputStream", "(Ljdk/nio/zipfs/ZipFileSystem$Entry;)Ljava/io/InputStream;", Hooks.READ_ENTRY))),
        Map.entry("cpw/mods/cl/ModuleClassLoader", List.of(new ResourceIndexPatch(),
            new MethodHookPatch("readerToClass", "(Ljava/lang/module/ModuleReader;Ljava/lang/module/ModuleReference;Ljava/lang/String;)Ljava/lang/Class;",
                null, Hooks.CLASS_LOADED))),
        Map.entry(JAR_OPENER, List.of(new UnionLockPatch())),
        Map.entry("cpw/mods/niofs/union/UnionFileSystem", List.of(
            new CallHookPatch("openFileSystem", "java/nio/file/FileSystems", "newFileSystem", "(Ljava/nio/file/Path;)Ljava/nio/file/FileSystem;", Hooks.OPEN_ZIP))),
        Map.entry("net/neoforged/fml/earlydisplay/PerformanceInfo", List.of(new CpuLoadPatch(), new WindowTextPatch())),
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
        // Roxy 0.5 looks for everything in one scan and deletes libraries after extracting them
        Map.entry("net/rasanovum/roxy/loader/RoxyDependencyLocator", List.of(
            beforeRoxy05(new RoxyScanPatch()),
            beforeRoxy05(new MethodHookPatch("extract", "(" + JAR_CONTENTS + "Ljava/lang/String;)Ljava/nio/file/Path;", Hooks.LOAD_LIBRARY, Hooks.STORE_LIBRARY)))),
        Map.entry("net/rasanovum/roxy/loader/RoxyFabricModReader", List.of(
            new MethodHookPatch("patchJar", "(Ljava/nio/file/Path;Lcom/google/gson/JsonObject;)Ljava/nio/file/Path;", Hooks.LOAD_VOXY, Hooks.STORE_VOXY))));

    private LoaderPatches() {
    }

    static void registerHooks() {
        Hooks.put(AccessListPatch.HOOK, new AccessTargets());
        Hooks.put(CpuLoadPatch.HOOK, new CpuLoadPatch.CpuLoad());
    }

    private static Patch beforeRoxy05(Patch patch) {
        return node -> node.methods.stream().anyMatch(method -> method.name.equals("containsVoxy")) && patch.apply(node);
    }

    private static Patch openMod(String method) {
        return new CallHookPatch(method, "cpw/mods/jarhandling/JarContents", "of", "(Ljava/util/Collection;)" + JAR_CONTENTS, Hooks.OPEN_MOD);
    }
}
