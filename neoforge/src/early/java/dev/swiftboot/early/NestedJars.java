package dev.swiftboot.early;

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import net.neoforged.fml.loading.moddiscovery.locators.JarInJarDependencyLocator;
import net.neoforged.jarjar.metadata.ContainedJarMetadata;
import net.neoforged.jarjar.metadata.MetadataIOHandler;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.neoforgespi.locating.IModFileReader;

/** FML loads nested jars one by one, and the ones it picks twice. Load each once, on several threads. */
final class NestedJars {
    private static final String METADATA = "META-INF/jarjar/metadata.json";
    // known to be thread-safe; with any other reader FML loads the jars itself
    private static final List<String> SAFE_READERS = List.of("net.neoforged.fml.", "net.rasanovum.roxy.");

    private record Location(IModFile parent, String path) {
    }

    private final Executor workers;
    private final Map<Location, FutureTask<Optional<IModFile>>> loaded = new ConcurrentHashMap<>();
    // set while we're calling FML's method, which our hook would intercept again
    private final ThreadLocal<Boolean> loading = ThreadLocal.withInitial(() -> false);
    private volatile Loader loader;

    NestedJars(Executor workers) {
        this.workers = workers;
    }

    /** {@code call}: JarInJarDependencyLocator.scanMods(List, IDiscoveryPipeline) */
    Object start(Object[] call) throws Exception {
        Loader candidate = new Loader((JarInJarDependencyLocator) call[0], (IDiscoveryPipeline) call[2]);
        if (candidate.hasSafeReaders() && candidate.makeThreadSafe()) {
            loader = candidate;
            for (Object mod : (List<?>) call[1]) {
                workers.execute(() -> prepareJarsIn((IModFile) mod));
            }
        }
        return null;
    }

    Object end(Object[] call) {
        loader = null;
        loaded.clear();
        return null;
    }

    /**
     * {@code call}: JarInJarDependencyLocator.loadModFileFrom(IModFile, Path, IDiscoveryPipeline). Null = run the
     * original.
     */
    Optional<IModFile> load(Object[] call) {
        if (loader == null || loading.get()) {
            return null;
        }
        FutureTask<Optional<IModFile>> task = task((IModFile) call[1], (Path) call[2]);
        task.run();
        try {
            return task.get();
        } catch (ExecutionException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private void prepareJarsIn(IModFile mod) {
        for (Path nested : nestedJars(mod)) {
            if (loader != null) {
                workers.execute(task(mod, nested));
            }
        }
    }

    private FutureTask<Optional<IModFile>> task(IModFile parent, Path nested) {
        return loaded.computeIfAbsent(new Location(parent, nested.toString()), location -> new FutureTask<>(() -> {
            Loader current = loader;
            loading.set(true);
            try {
                Optional<IModFile> result = current.load(parent, nested);
                result.ifPresent(mod -> workers.execute(() -> prepareJarsIn(mod)));
                return result;
            } finally {
                loading.set(false);
            }
        }));
    }

    private static List<Path> nestedJars(IModFile mod) {
        Path metadata = mod.findResource(METADATA);
        if (Files.notExists(metadata)) {
            return List.of();
        }
        try (InputStream input = Files.newInputStream(metadata)) {
            return MetadataIOHandler.fromStream(input).stream()
                .flatMap(contents -> contents.jars().stream()).map(ContainedJarMetadata::path).map(Path::of).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    // calls FML's own loadModFileFrom
    private static final class Loader {
        private final JarInJarDependencyLocator locator;
        private final IDiscoveryPipeline pipeline;
        private final MethodHandle load;

        Loader(JarInJarDependencyLocator locator, IDiscoveryPipeline pipeline) throws ReflectiveOperationException {
            this.locator = locator;
            this.pipeline = pipeline;
            this.load = TrustedLookup.get().findVirtual(JarInJarDependencyLocator.class, "loadModFileFrom",
                MethodType.methodType(Optional.class, IModFile.class, Path.class, IDiscoveryPipeline.class));
        }

        /** FML 4.0.46 and later note the loaded jars in a plain HashMap. False if the locator has state we don't know. */
        boolean makeThreadSafe() {
            for (Field field : JarInJarDependencyLocator.class.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                if (!field.getName().equals("createdModFiles") || field.getType() != Map.class) {
                    return false;
                }
                // FML holds the lock of a bin while it loads a jar; with many bins, jars rarely wait for each other
                TrustedLookup.replace(locator, field, new ConcurrentHashMap<>(1024));
            }
            return true;
        }

        boolean hasSafeReaders() throws ReflectiveOperationException {
            MethodHandles.Lookup lookup = TrustedLookup.get();
            try {
                Object discoverer = lookup.unreflectGetter(pipeline.getClass().getDeclaredField("this$0")).invoke(pipeline);
                Iterable<?> readers = (Iterable<?>) lookup.unreflectGetter(discoverer.getClass().getDeclaredField("modFileReaders"))
                    .invoke(discoverer);
                for (Object reader : readers) {
                    if (!(reader instanceof IModFileReader) || SAFE_READERS.stream().noneMatch(reader.getClass().getName()::startsWith)) {
                        return false;
                    }
                }
                return true;
            } catch (ReflectiveOperationException error) {
                throw error;
            } catch (Throwable error) {
                throw new IllegalStateException(error);
            }
        }

        @SuppressWarnings("unchecked")
        Optional<IModFile> load(IModFile parent, Path nested) throws Exception {
            try {
                return (Optional<IModFile>) load.invoke(locator, parent, nested, pipeline);
            } catch (Exception | Error error) {
                throw error;
            } catch (Throwable error) {
                throw new IllegalStateException(error);
            }
        }
    }
}
