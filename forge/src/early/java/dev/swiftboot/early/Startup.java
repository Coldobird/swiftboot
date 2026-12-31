package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.ModDirTransformerDiscoverer;

final class Startup {
    private static Startup current;

    private final Path game;
    private final Path mods;
    private final Path cache;
    private final Workers workers = new Workers();
    private final ZipPreloader zips = new ZipPreloader();
    private final ScanCache scans;
    private StartLog log;

    private Startup(Path game) {
        this.game = game;
        mods = game.resolve("mods");
        cache = cacheIn(game);
        scans = new ScanCache(cache.resolve("scans.bin"));
    }

    static synchronized void begin(Path game) {
        if (current == null) {
            current = new Startup(game.toAbsolutePath().normalize());
            current.start();
        }
    }

    static Path cacheIn(Path game) {
        return game.resolve(".cache/swiftboot");
    }

    static boolean isDisabled() {
        return Boolean.getBoolean("swiftboot.disable");
    }

    // FML only knows it later, but its jar is named after it: fmlloader-1.20.1-47.4.32.jar
    private static String forgeVersion() {
        Matcher jar = Pattern.compile("fmlloader-([\\w.-]{1,40})\\.jar").matcher(String.valueOf(FMLPaths.class.getProtectionDomain().getCodeSource()));
        return jar.find() ? jar.group(1) : "unknown";
    }

    private void start() {
        log = StartLog.begin(game, "Swiftboot " + OwnJar.version() + ", Forge " + forgeVersion());
        Settings settings = new Settings(game.resolve("config/swiftboot.properties"));
        settings.openToGame();
        Log.write("Settings: " + settings.describe());
        if (settings.showsTimer()) {
            WindowTimer.show();
        }
        InstalledMods installed = new InstalledMods(game);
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
        Hooks.register(Hooks.OPEN_ZIP, ThrowingFunction.unchecked(zips::open));
        Hooks.register(Hooks.MAY_BE_FABRIC, FabricJars::mayBeFabric);
        Hooks.put(Hooks.CONSTRUCTION_ORDER, new ConstructionOrder());
        LaunchHooks.optional(Hooks.LOAD_SCAN, scans::load);
        LaunchHooks.optional(Hooks.STORE_SCAN, scans::store);
        LaunchHooks.optional(Hooks.SCAN_FINISHED, this::scanFinished);
        try {
            Hooks.put(Hooks.RESOURCE_INDEX, new ResourceIndex());
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.problem("Could not index mod resources", error);
        }
        try {
            PackageNames packages = new PackageNames();
            LaunchHooks.optional(Hooks.PACKAGES, packages::of);
            LaunchHooks.optional(Hooks.FOLDER_OF, packages::folderOf);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.problem("Could not set up fast package listing", error);
        }
        try {
            Hooks.put(Hooks.MAY_EXIST, (Predicate<Path>) new ExistsCheck()::mayExist);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.problem("Could not set up fast file checks", error);
        }
        scans.prepare(workers);
        try {
            ConcurrentFileSystems.enable();
        } catch (Throwable error) {
            Log.problem("Could not enable parallel jar opening", error);
        }
        AgentLoader.load();
        zips.preload(modFiles(), workers);
        log.step("Early part is ready");
    }

    static synchronized void discoveryFinished() {
        if (current != null) {
            current.log.step("Found the mods");
            current.workers.start(current.zips::finish);
        }
    }

    private Object scanFinished(Object[] call) {
        workers.start(scans::save);
        return null;
    }

    // jars from the mods folder, in Forge's order
    private List<Path> modFiles() {
        List<Path> services = ModDirTransformerDiscoverer.allExcluded();
        // find() already has the attributes. Checking each jar again is slow on Windows.
        try (Stream<Path> files = Files.find(mods, 1, (file, attributes) -> attributes.isRegularFile(), FileVisitOption.FOLLOW_LINKS)) {
            return files.filter(file -> file.toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                .filter(file -> !services.contains(file))
                .sorted((a, b) -> a.toString().compareToIgnoreCase(b.toString()))
                .toList();
        } catch (IOException | UncheckedIOException e) {
            // Forge will report it
            return List.of();
        }
    }
}
