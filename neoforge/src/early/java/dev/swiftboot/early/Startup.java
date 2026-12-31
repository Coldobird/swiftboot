package dev.swiftboot.early;

import com.electronwill.nightconfig.core.file.FileConfig;
import cpw.mods.jarhandling.JarContents;
import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipInputStream;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.ModDirTransformerDiscoverer;

final class Startup {
    private static final String LIBRARIES = "jars ";
    private static final String SEPARATOR = "\t";
    private static Startup current;

    private final Path mods = FMLPaths.MODSDIR.get().toAbsolutePath().normalize();
    private final Path cache = cacheIn(FMLPaths.GAMEDIR.get().toAbsolutePath().normalize());
    private final Workers workers = new Workers();
    private final LastLaunch lastLaunch = new LastLaunch(cache.resolve("last-launch.txt"));
    private final ModDescriptions descriptions = new ModDescriptions();
    private final JarFiles jarFiles = JarFiles.open();
    private final JarPreloader jars = new JarPreloader(descriptions, jarFiles == null ? contents -> { } : jarFiles::findPackages);
    private final OpenZips zips = new OpenZips();
    private final VoxyCache voxy = new VoxyCache(cache.resolve("voxy"), mods, FMLPaths.CONFIGDIR.get());
    private final NestedJars nestedJars = new NestedJars(workers);
    private final CoreModWarmup coreMods = new CoreModWarmup(lastLaunch);
    private final ScanCache scans = new ScanCache(cache.resolve("scans.bin"));
    private StartLog log;

    private Startup() {
    }

    /**
     * Called from every entry point, only the first call counts. Doesn't use a background thread because
     * retransforming classes while graphics drivers load is a bad idea.
     */
    static synchronized Startup begin(String... arguments) {
        if (current == null) {
            current = new Startup();
            current.start(List.of(arguments));
        }
        return current;
    }

    static Path cacheIn(Path game) {
        return game.resolve(".cache/swiftboot");
    }

    static boolean isDisabled() {
        return Boolean.getBoolean("swiftboot.disable");
    }

    // the other arguments are private, they include the login
    private static String version(List<String> arguments, String name) {
        int index = arguments.indexOf(name) + 1;
        String version = index > 0 && index < arguments.size() ? arguments.get(index) : "";
        return version.matches("[\\w.+-]{1,40}") ? version : "unknown";
    }

    private void start(List<String> arguments) {
        log = StartLog.begin(FMLPaths.GAMEDIR.get().toAbsolutePath().normalize(),
            "Swiftboot " + OwnJar.version() + ", NeoForge " + version(arguments, "--fml.neoForgeVersion") + ", Minecraft " + version(arguments, "--fml.mcVersion"));
        Settings settings = new Settings(FMLPaths.CONFIGDIR.get().resolve("swiftboot.properties"));
        settings.openToGame();
        Log.write("Settings: " + settings.describe());
        if (settings.showsTimer()) {
            WindowTimer.show();
        }
        InstalledMods installed = new InstalledMods(FMLPaths.GAMEDIR.get().toAbsolutePath().normalize());
        if (settings.skipsRepeatedCodeChecks()) {
            new BytecodeChecks(cache.resolve("checked-mods.txt"), installed).begin();
        }
        if (settings.showsMenuEarly()) {
            new EarlyMenuSafety(cache.resolve("early-menu-unfinished.txt"), installed).begin();
        }
        new ClassLoading(cache, installed, workers).begin(settings.usesDll());
        log.describeWindows();
        log.whenMenuShows(() -> { });
        LaunchHooks.whenLoaded(log::finish);
        LaunchHooks.when(Hooks.FAILED, () -> log.step("Minecraft or a mod failed to load"));
        registerHooks();
        voxy.prepare(workers);
        scans.prepare(workers);
        coreMods.prepare(workers);
        installPatches();
    }

    void discoveryFinished() {
        log.step("Found the mods");
        zips.finish();
        workers.start(() -> {
            jars.finish();
            descriptions.discoveryFinished();
            voxy.save();
        });
    }

    private Object scanFinished(Object[] call) {
        workers.start(scans::save);
        workers.start(lastLaunch::save);
        return null;
    }

    private void registerHooks() {
        if (jarFiles != null) {
            Hooks.put(JarFiles.HOOK, jarFiles);
        }
        Hooks.register(Hooks.OPEN_ZIP, ThrowingFunction.unchecked(zips::open));
        Hooks.register(Hooks.OPEN_MOD, this::openMod);
        Hooks.register(Hooks.REQUIRE_TEXT, (Object[] call) -> zips.requireText((Path) call[0], (String) call[1], (String) call[2]));
        Hooks.register(Hooks.NESTED_NAMES, ThrowingFunction.<Path, ZipInputStream>unchecked(zips::nestedNames));
        Hooks.register(Hooks.LOAD_TOML, (FileConfig file) -> {
            descriptions.load(file);
            return null;
        });
        LaunchHooks.optional(Hooks.PARSED_TOML, call -> descriptions.copyOf((FileConfig) call[0]));
        LaunchHooks.optional(Hooks.JAR_ATTRIBUTES, call -> descriptions.ofJar((File) call[0]));
        LaunchHooks.optional(Hooks.LOAD_VOXY, voxy::loadPatched);
        LaunchHooks.optional(Hooks.STORE_VOXY, voxy::storePatched);
        LaunchHooks.optional(Hooks.LOAD_LIBRARY, voxy::loadLibrary);
        LaunchHooks.optional(Hooks.STORE_LIBRARY, voxy::storeLibrary);
        LaunchHooks.optional(Hooks.NESTED_SCAN_START, nestedJars::start);
        LaunchHooks.optional(Hooks.NESTED_SCAN_END, nestedJars::end);
        LaunchHooks.optional(Hooks.LOAD_NESTED, nestedJars::load);
        LaunchHooks.optional(Hooks.SCRIPTS_START, coreMods::await);
        LaunchHooks.optional(Hooks.LOAD_SCAN, scans::load);
        LaunchHooks.optional(Hooks.STORE_SCAN, scans::store);
        LaunchHooks.optional(Hooks.SCAN_FINISHED, this::scanFinished);
        try {
            Hooks.put(Hooks.RESOURCE_INDEX, new ResourceIndex());
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.problem("Could not index mod resources", error);
        }
    }

    private void installPatches() {
        try {
            ConcurrentFileSystems.enable();
        } catch (Throwable error) {
            Log.problem("Could not enable parallel jar opening", error);
        }
        AgentLoader.load();
        jars.preload(expectedJars(), workers);
        log.step("Early part is ready");
    }

    // jars FML is about to open, in order: the game itself (noted by the last launch), then the mods folder
    private List<List<Path>> expectedJars() {
        List<List<Path>> expected = new ArrayList<>();
        for (String note : lastLaunch.all(LIBRARIES)) {
            expected.add(Stream.of(note.split(SEPARATOR)).map(Path::of).toList());
        }
        List<Path> services = ModDirTransformerDiscoverer.allExcluded();
        // find() already has the attributes. Checking each jar again is slow on Windows.
        try (Stream<Path> files = Files.find(mods, 1, (file, attributes) -> attributes.isRegularFile(), FileVisitOption.FOLLOW_LINKS)) {
            files.filter(file -> file.toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                .filter(file -> !services.contains(file))
                .sorted((a, b) -> a.toString().compareToIgnoreCase(b.toString()))
                .forEach(file -> expected.add(List.of(file)));
        } catch (IOException | UncheckedIOException e) {
            // FML will report it
        }
        return expected;
    }

    private JarContents openMod(Collection<Path> files) {
        if (files.stream().allMatch(this::isLibrary)) {
            lastLaunch.add(LIBRARIES + files.stream().map(Path::toString).collect(Collectors.joining(SEPARATOR)));
        }
        return jars.take(files);
    }

    private boolean isLibrary(Path file) {
        return file.getFileSystem() == FileSystems.getDefault() && !file.startsWith(mods) && !file.startsWith(System.getProperty("java.io.tmpdir"));
    }
}
