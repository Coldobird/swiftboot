package dev.swiftboot.early;

import cpw.mods.jarhandling.JarContents;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.stream.Stream;

/** Caches the jar Roxy builds from Voxy on every launch, and the libraries it extracts from it. */
final class VoxyCache {
    // bump when the stored files change
    private static final String FORMAT = "2";
    private static final List<String> ENVIRONMENT = List.of("java.version", "os.name", "os.arch", "java.class.path", "legacyClassPath", "jdk.module.path");
    // dev-only options that make Roxy read mappings from outside the mods folder
    private static final List<String> MAPPING_OVERRIDES = List.of("roxy.neoformMappings", "roxy.intermediaryMapping");

    private final Path mods;
    private final FutureTask<FileCache> files;

    VoxyCache(Path directory, Path mods, Path config) {
        this.mods = mods;
        this.files = new FutureTask<>(() -> new FileCache(directory, key(mods, config.resolve("roxy-compat.json"))));
    }

    void prepare(Executor workers) {
        workers.execute(files);
    }

    /** {@code call}: RoxyFabricModReader.patchJar(Path, JsonObject) */
    Path loadPatched(Object[] call) {
        Path jar = (Path) call[0];
        FileCache cache = files();
        return cache != null && isInModsFolder(jar) ? cache.find(patchedName(jar)) : null;
    }

    Path storePatched(Object[] call) {
        Path jar = (Path) call[0];
        FileCache cache = files();
        if (cache != null && isInModsFolder(jar) && !cache.contains((Path) call[2])) {
            cache.add(patchedName(jar), (Path) call[2]);
        }
        return null;
    }

    /** {@code call}: RoxyDependencyLocator.extract(JarContents, String). Only handles jars from this cache. */
    Path loadLibrary(Object[] call) {
        Path jar = ((JarContents) call[0]).getPrimaryPath();
        FileCache cache = files();
        return cache != null && cache.contains(jar) ? cache.find(libraryName(jar, call)) : null;
    }

    Path storeLibrary(Object[] call) {
        Path jar = ((JarContents) call[0]).getPrimaryPath();
        FileCache cache = files();
        if (cache != null && call[2] != null && cache.contains(jar) && !cache.contains((Path) call[2])) {
            cache.add(libraryName(jar, call), (Path) call[2]);
        }
        return null;
    }

    void save() throws IOException {
        FileCache cache = files();
        if (cache != null) {
            cache.save();
        }
    }

    private boolean isInModsFolder(Path jar) {
        return mods.equals(jar.getParent());
    }

    private static String patchedName(Path jar) {
        return "patched " + jar.getFileName();
    }

    private static String libraryName(Path jar, Object[] call) {
        return "library " + jar.getFileName() + " " + call[1];
    }

    // null if we can't predict the result
    private FileCache files() {
        files.run();
        try {
            return files.get();
        } catch (ExecutionException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    // includes every other mod, because Roxy looks up classes from mods with early services while rewriting
    private static String key(Path mods, Path config) throws IOException {
        for (String property : MAPPING_OVERRIDES) {
            if (System.getProperty(property) != null) {
                throw new IOException(property + " is set");
            }
        }
        if (Files.exists(Path.of(System.getProperty("user.home"), ".gradle/caches/modules-2/files-2.1/net.fabricmc/intermediary/1.21.1"))) {
            throw new IOException("Roxy uses mappings from the Gradle cache");
        }
        List<String> inputs = new ArrayList<>();
        inputs.add(FORMAT);
        for (String property : ENVIRONMENT) {
            inputs.add(property + "=" + System.getProperty(property));
        }
        inputs.add(Files.readString(config));
        try (Stream<Path> entries = Files.list(mods)) {
            Path self = OwnJar.path();
            for (Path mod : entries.filter(entry -> !entry.equals(self)).sorted().toList()) {
                BasicFileAttributes attributes = Files.readAttributes(mod, BasicFileAttributes.class);
                inputs.add(mod.getFileName() + "|" + attributes.size() + "|" + attributes.lastModifiedTime().toMillis());
            }
        }
        return Checksum.of(inputs);
    }
}
