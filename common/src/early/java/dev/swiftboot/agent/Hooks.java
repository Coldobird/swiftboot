package dev.swiftboot.agent;

import java.util.function.Function;

/**
 * System property names patched classes use to find our functions. System properties are visible from every class
 * loader, but signatures can only use JDK types.
 */
public final class Hooks {
    /** {@code Path -> FileSystem}, opens a zip for SecureJarHandler */
    public static final String OPEN_ZIP = "swiftboot.openZip";
    /** {@code Collection<Path> -> JarContents}, opens a mod's files for FML */
    public static final String OPEN_MOD = "swiftboot.openMod";
    /** {@code Path -> ZipInputStream}, names of the nested jars, for Roxy */
    public static final String NESTED_NAMES = "swiftboot.nestedNames";
    /** {@code Object[]{Path, String entry, String text} -> Path}, throws if the jar has no such entry with this text */
    public static final String REQUIRE_TEXT = "swiftboot.requireText";
    public static final String LOAD_VOXY = "swiftboot.loadVoxy";
    public static final String STORE_VOXY = "swiftboot.storeVoxy";
    public static final String LOAD_LIBRARY = "swiftboot.loadLibrary";
    public static final String STORE_LIBRARY = "swiftboot.storeLibrary";
    public static final String NESTED_SCAN_START = "swiftboot.nestedScanStart";
    public static final String NESTED_SCAN_END = "swiftboot.nestedScanEnd";
    public static final String LOAD_NESTED = "swiftboot.loadNested";
    public static final String SCRIPTS_START = "swiftboot.scriptsStart";

    public static final String LOAD_SCAN = "swiftboot.loadScan";
    public static final String STORE_SCAN = "swiftboot.storeScan";
    /** {@code BiFunction<Collection, String, Collection>}, modules that might have the resource */
    public static final String RESOURCE_INDEX = "swiftboot.resourceIndex";
    public static final String SCAN_FINISHED = "swiftboot.scanFinished";
    /**
     * {@code Object[]{ClassLoader, ModuleReader, ModuleReference, String name, Class} -> ?}, after the mod loader
     * loads a class
     */
    public static final String CLASS_LOADED = "swiftboot.classLoaded";
    /** {@code Object[]{service, String name, Boolean transformed, Integer flags} -> ClassNode}, reads a class for Mixin */
    public static final String MIXIN_CLASS = "swiftboot.mixinClass";
    /** {@code Object[]{FileSystem zip, Object entry} -> InputStream}, reads an entry for the JDK's zip file system */
    public static final String READ_ENTRY = "swiftboot.readEntry";
    /** {@code Object[]{service, Type, Boolean isEmpty, String reason} -> ?}, before Mixin votes on a class */
    public static final String MIXIN_VOTE = "swiftboot.mixinVote";
    /** {@code Predicate<String>}, true if no mixin targets the class; false until the mixins are known */
    public static final String NO_MIXINS = "swiftboot.noMixins";
    /** {@code Object[]{transformer, byte[] code, String name, String reason} -> byte[]}, final bytes if already known */
    public static final String TRANSFORM = "swiftboot.transform";
    /** {@code Object[]{transformer, byte[] code, String name, String reason, byte[] result} -> ?} */
    public static final String TRANSFORMED = "swiftboot.transformed";
    /** {@code FileConfig -> ?}, loads a mods.toml for FML unless it's already parsed */
    public static final String LOAD_TOML = "swiftboot.loadToml";
    /** {@code Object[]{FileConfig} -> UnmodifiableConfig}, contents of that mods.toml if parsed */
    public static final String PARSED_TOML = "swiftboot.parsedToml";
    /** {@code Object[]{File jar} -> Attributes}, main manifest attributes for Mixin if known */
    public static final String JAR_ATTRIBUTES = "swiftboot.jarAttributes";
    // set if the open file system maps are safe to use from several threads
    public static final String CONCURRENT_MAPS = "swiftboot.concurrentMaps";

    private Hooks() {
    }

    static boolean isRegistered(String name) {
        return System.getProperties().containsKey(name);
    }

    public static <A> void register(String name, Function<A, ?> function) {
        System.getProperties().put(name, function);
    }
}
