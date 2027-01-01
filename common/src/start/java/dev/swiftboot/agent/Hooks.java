package dev.swiftboot.agent;

import java.util.function.Function;

/**
 * System property names under which patched classes and the game mod find our functions. System properties are visible
 * from every class loader, but signatures can only use JDK types. {@link HookProperties} keeps them out of listings. On
 * NeoForge and Forge the game mod can't see this class, so it repeats the names it needs.
 */
public final class Hooks {
    /** {@code Path -> FileSystem}, opens a zip for SecureJarHandler */
    public static final String OPEN_ZIP = "swiftboot.openZip";
    /** {@code Collection<Path> -> JarContents}, opens a mod's files for FML */
    public static final String OPEN_MOD = "swiftboot.openMod";
    /** {@code Object[]{FileSystem zip, Object entry} -> InputStream}, reads an entry for the JDK's zip file system */
    public static final String READ_ENTRY = "swiftboot.readEntry";
    /** {@code Predicate<Path>}, false if the file is definitely missing */
    public static final String MAY_EXIST = "swiftboot.mayExist";
    /** {@code Object[]{Jar} -> Set<String>}, packages of the jar, null = let SecureJarHandler scan it */
    public static final String PACKAGES = "swiftboot.packages";
    /** {@code Object[]{Path} -> Path}, the real folder behind a path in a mod that is a folder */
    public static final String FOLDER_OF = "swiftboot.folderOf";
    // set if the open file system maps are safe to use from several threads
    public static final String CONCURRENT_MAPS = "swiftboot.concurrentMaps";

    /** {@code FileConfig -> ?}, loads a mods.toml for FML unless it's already parsed */
    public static final String LOAD_TOML = "swiftboot.loadToml";
    /** {@code Object[]{FileConfig} -> UnmodifiableConfig}, contents of that mods.toml if parsed */
    public static final String PARSED_TOML = "swiftboot.parsedToml";
    /** {@code Object[]{File jar} -> Attributes}, main manifest attributes for Mixin if known */
    public static final String JAR_ATTRIBUTES = "swiftboot.jarAttributes";
    public static final String NESTED_SCAN_START = "swiftboot.nestedScanStart";
    public static final String NESTED_SCAN_END = "swiftboot.nestedScanEnd";
    public static final String LOAD_NESTED = "swiftboot.loadNested";
    public static final String SCRIPTS_START = "swiftboot.scriptsStart";
    public static final String LOAD_SCAN = "swiftboot.loadScan";
    public static final String STORE_SCAN = "swiftboot.storeScan";
    public static final String SCAN_FINISHED = "swiftboot.scanFinished";
    /** {@code BiFunction<Executor, IModInfo, Executor>}, runs a mod's construction after the mods it requires */
    public static final String CONSTRUCTION_ORDER = "swiftboot.constructionOrder";

    /** {@code String -> String}, changes the line about memory in the loading window */
    public static final String WINDOW_TEXT = "swiftboot.windowText";
    /** {@code Long}, when that line was last changed. The game hides its own timer while the window shows one. */
    public static final String WINDOW_TIMER_SHOWN = "swiftboot.windowTimerShown";

    /** {@code Path -> Boolean}, false if Connector can skip the jar because it's not a Fabric mod */
    public static final String MAY_BE_FABRIC = "swiftboot.mayBeFabric";
    /** {@code Path -> ZipInputStream}, names of the nested jars, for Roxy */
    public static final String NESTED_NAMES = "swiftboot.nestedNames";
    /** {@code Object[]{Path, String entry, String text} -> Path}, throws if the jar has no such entry with this text */
    public static final String REQUIRE_TEXT = "swiftboot.requireText";
    public static final String LOAD_VOXY = "swiftboot.loadVoxy";
    public static final String STORE_VOXY = "swiftboot.storeVoxy";
    public static final String LOAD_LIBRARY = "swiftboot.loadLibrary";
    public static final String STORE_LIBRARY = "swiftboot.storeLibrary";

    /** {@code BiFunction<Collection, String, Collection>}, modules that might have the resource */
    public static final String RESOURCE_INDEX = "swiftboot.resourceIndex";
    /**
     * {@code Object[]{ClassLoader, ModuleReader, ModuleReference, String name, Class} -> ?}, after the mod loader
     * loads a class
     */
    public static final String CLASS_LOADED = "swiftboot.classLoaded";
    /** {@code Object[]{service, String name, Boolean transformed, Integer flags} -> ClassNode}, reads a class for Mixin */
    public static final String MIXIN_CLASS = "swiftboot.mixinClass";
    /** {@code Object[]{service, Type, Boolean isEmpty, String reason} -> ?}, before Mixin votes on a class */
    public static final String MIXIN_VOTE = "swiftboot.mixinVote";
    /** {@code Predicate<String>}, true if no mixin targets the class; false until the mixins are known */
    public static final String NO_MIXINS = "swiftboot.noMixins";
    /** {@code Object[]{transformer, byte[] code, String name, String reason} -> byte[]}, final bytes if already known */
    public static final String TRANSFORM = "swiftboot.transform";
    /** {@code Object[]{transformer, byte[] code, String name, String reason, byte[] result} -> ?} */
    public static final String TRANSFORMED = "swiftboot.transformed";

    /** {@code Runnable}, before the game's first class runs, when every mixin plugin is loaded. Not set if nothing waits for it. */
    public static final String GAME_STARTS = "swiftboot.gameStarts";

    // called by the game mod

    /** {@code Runnable}, removes the agent's transformer before the first mod is constructed */
    public static final String DETACH = "swiftboot.detach";
    /**
     * {@code Consumer<Boolean>}, true when loading starts, false once it finished or the player quit. Not set if the early
     * menu is off.
     */
    public static final String EARLY_MENU_RISK = "swiftboot.earlyMenuRisk";
    /** {@code Runnable}, when the loading screen closes */
    public static final String MENU_SHOWN = "swiftboot.menuShown";
    /** {@code Runnable}, when everything loaded without errors */
    public static final String LOADED = "swiftboot.loaded";
    /** {@code Runnable}, when the game or a mod failed to load */
    public static final String FAILED = "swiftboot.failed";
    /** {@code Predicate<String>}, true if the setting is on */
    public static final String IS_SETTING_ON = "swiftboot.isSettingOn";
    /** {@code BiConsumer<String, Boolean>}, changes a setting for the next launch */
    public static final String CHANGE_SETTING = "swiftboot.changeSetting";

    // for bug reports

    /** {@code BiConsumer<String, Throwable>}, writes to our log file. The error can be null. */
    public static final String LOG = "swiftboot.log";
    /** {@code Supplier<String>}, what a player can add to a bug report */
    public static final String REPORT = "swiftboot.report";
    /** {@code Consumer<String>}, gets the graphics card and driver when the menu shows */
    public static final String GRAPHICS = "swiftboot.graphics";

    private Hooks() {
    }

    static boolean isRegistered(String name) {
        return System.getProperties().containsKey(name);
    }

    public static <A> void register(String name, Function<A, ?> function) {
        put(name, function);
    }

    public static void put(String name, Object hook) {
        HookProperties.install();
        System.getProperties().put(name, hook);
    }
}
