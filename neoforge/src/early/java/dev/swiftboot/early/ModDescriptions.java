package dev.swiftboot.early;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.FileConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import cpw.mods.jarhandling.JarContents;
import java.io.File;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.Attributes;

/** The mods.toml and manifest of each preloaded jar. FML and Mixin would read them one jar at a time. */
final class ModDescriptions {
    private static final String TOML = "META-INF/neoforge.mods.toml";

    private final Map<Path, UnmodifiableConfig> tomls = new ConcurrentHashMap<>();
    private final Map<File, Attributes> manifests = new ConcurrentHashMap<>();

    void read(List<Path> files, JarContents contents) {
        if (files.size() == 1 && contents.getManifest() != null && !contents.getManifest().getMainAttributes().isEmpty()) {
            manifests.put(files.get(0).toFile(), contents.getManifest().getMainAttributes());
        }
        Optional<URI> toml = contents.findFile(TOML);
        if (toml.isPresent()) {
            Path file = Path.of(toml.get());
            tomls.put(key(file), parse(file));
        }
    }

    /** Replaces {@code FileConfig.load()}. */
    void load(FileConfig file) {
        if (!tomls.containsKey(key(file.getNioPath()))) {
            file.load();
        }
    }

    UnmodifiableConfig copyOf(FileConfig file) {
        return tomls.get(key(file.getNioPath()));
    }

    Attributes ofJar(File jar) {
        return manifests.get(jar);
    }

    void discoveryFinished() {
        tomls.clear();
    }

    private static Path key(Path file) {
        return file.toAbsolutePath().normalize();
    }

    // same steps as FML
    private static UnmodifiableConfig parse(Path file) {
        FileConfig config = FileConfig.builder(file).build();
        config.load();
        config.close();
        TomlFormat format = TomlFormat.instance();
        CommentedConfig copy = format.createParser().parse(format.createWriter().writeToString(config));
        return copy.unmodifiable();
    }
}
