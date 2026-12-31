package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;

final class ClassLoading {
    // by the time one of these loads, everything that can transform game classes is known
    static final List<String> FIRST_CLASSES = List.of(
        "net.minecraft.client.main.Main", "net.minecraft.server.Main", "net.minecraft.data.Main");
    private static Runnable onClient;

    private final Path cache;
    private final InstalledMods installed;
    private final Workers workers;

    ClassLoading(Path cache, InstalledMods installed, Workers workers) {
        this.cache = cache;
        this.installed = installed;
        this.workers = workers;
    }

    void begin(boolean useDll) {
        if (useDll && NativeCode.install(cache)) {
            onClient = this::beginClient;
        }
        MetaspaceTuning metaspace = new MetaspaceTuning();
        metaspace.begin();
        LaunchHooks.whenLoaded(metaspace::finish);
        UnchangedClasses unchanged = new UnchangedClasses(cachedList("unchanged-classes.txt"), ClassLoading::hasNoMixins);
        LaunchHooks.optional(Hooks.TRANSFORM, call -> unchanged.skip(call[0], (byte[]) call[1], (String) call[2], (String) call[3]));
        LaunchHooks.optional(Hooks.TRANSFORMED, call -> {
            unchanged.transformed((byte[]) call[1], (String) call[2], (String) call[3], (byte[]) call[4]);
            return null;
        });
        LaunchHooks.whenLoaded(unchanged::save);
        preload(unchanged);
    }

    // ModLauncher sets the launch target after constructing the services, before initialize.
    static void launchTarget(String target) {
        if (onClient != null && target.contains("client")) {
            onClient.run();
        }
        onClient = null;
    }

    private void beginClient() {
        NativeCode.closeInBackground();
        LaunchHooks.when(Hooks.MENU_SHOWN, NativeCode::stopBackgroundClosing);
        LaunchHooks.when(Hooks.FAILED, NativeCode::stopBackgroundClosing);
        try {
            MappedZips mapped = new MappedZips();
            LaunchHooks.optional(Hooks.READ_ENTRY, call -> mapped.read((FileSystem) call[0], call[1]));
            Runnable closeZips = () -> workers.start(mapped::finish);
            LaunchHooks.whenLoaded(closeZips);
            LaunchHooks.when(Hooks.FAILED, closeZips);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.problem("Java reads zips itself", error);
        }
    }

    private void preload(UnchangedClasses unchanged) {
        MixinClassPreloader mixins = new MixinClassPreloader(cachedList("mixin-classes.txt"), workers);
        Hooks.register(Hooks.MIXIN_VOTE, (Object[] call) -> {
            mixins.beforeVote((String) call[3]);
            return null;
        });
        // older Mixin versions don't pass flags
        LaunchHooks.optional(Hooks.MIXIN_CLASS, call -> {
            Integer flags = call.length > 3 ? (Integer) call[3] : null;
            return mixins.find(call[0], (String) call[1], (Boolean) call[2], flags);
        });
        ClassPreloader classes = new ClassPreloader(cachedList("classes.txt"), unchanged::contains);
        LaunchHooks.optional(Hooks.CLASS_LOADED, call -> {
            String name = (String) call[3];
            if (FIRST_CLASSES.contains(name)) {
                Log.write("Starting Minecraft");
                mixins.finish();
            }
            classes.loaded((ClassLoader) call[0], name, (Class<?>) call[4]);
            return null;
        });
        LaunchHooks.whenLoaded(classes::save);
    }

    private CachedList cachedList(String file) {
        return new CachedList(cache.resolve(file), installed);
    }

    // false until the mixins are known
    @SuppressWarnings("unchecked")
    private static boolean hasNoMixins(String name) {
        return System.getProperties().get(Hooks.NO_MIXINS) instanceof Predicate<?> noMixins && ((Predicate<String>) noMixins).test(name);
    }
}
