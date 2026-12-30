package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;

import cpw.mods.jarhandling.JarContents;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.moddiscovery.locators.JarInJarDependencyLocator;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.neoforgespi.locating.IModFileReader;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;

/** Loads nested jars with FML's own locator, on several threads like in the game. */
public final class NestedJarsTest {
    private static final int ROUNDS = 4;
    private static final int MODS = 40;
    private static final int JARS_PER_MOD = 5;

    // calls the hooks where the agent puts them
    private static final class HookedLocator extends JarInJarDependencyLocator {
        private final NestedJars nestedJars = new NestedJars(new Workers());

        void scan(List<IModFile> mods, IDiscoveryPipeline pipeline) throws Exception {
            Object[] call = {this, mods, pipeline};
            nestedJars.start(call);
            try {
                scanMods(mods, pipeline);
            } finally {
                nestedJars.end(call);
            }
        }

        @Override
        protected Optional<IModFile> loadModFileFrom(IModFile parent, Path path, IDiscoveryPipeline pipeline) {
            Optional<IModFile> loaded = nestedJars.load(new Object[] {this, parent, path, pipeline});
            return loaded != null ? loaded : super.loadModFileFrom(parent, path, pipeline);
        }
    }

    // same fields as FML's ModDiscoverer, NestedJars looks at them
    private static final class Discoverer {
        private final List<IModFileReader> modFileReaders = List.of();
        private final Set<String> added = new TreeSet<>();
        private final Set<Thread> threads = ConcurrentHashMap.newKeySet();

        private final class Pipeline implements IDiscoveryPipeline {
            @Override
            public Optional<IModFile> addPath(List<Path> paths, ModFileDiscoveryAttributes attributes, IncompatibleFileReporting reporting) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<IModFile> addJarContent(JarContents contents, ModFileDiscoveryAttributes attributes, IncompatibleFileReporting reporting) {
                throw new UnsupportedOperationException();
            }

            @Override
            public boolean addModFile(IModFile mod) {
                return added.add(mod.getFileName());
            }

            @Override
            public IModFile readModFile(JarContents contents, ModFileDiscoveryAttributes attributes) {
                threads.add(Thread.currentThread());
                return modFile(contents.getPrimaryPath());
            }

            @Override
            public void addIssue(ModLoadingIssue issue) {
                throw new AssertionError(issue);
            }
        }
    }

    private final Path folder;
    private final List<IModFile> mods = new ArrayList<>();
    private final Set<String> expected = new TreeSet<>();

    private NestedJarsTest(Path folder) {
        this.folder = folder;
    }

    public static void main(String[] args) throws Exception {
        Path folder = Files.createTempDirectory("swiftboot-nested");
        try {
            new NestedJarsTest(folder).run();
        } finally {
            deleteFolder(folder);
        }
    }

    private void run() throws Exception {
        for (int i = 0; i < MODS; i++) {
            writeMod(i);
        }
        int mostThreads = 0;
        for (int round = 0; round < ROUNDS; round++) {
            // every round extracts the jars again
            FMLPaths.loadAbsolutePaths(folder.resolve("game" + round));
            Discoverer discoverer = new Discoverer();
            new HookedLocator().scan(mods, discoverer.new Pipeline());
            check(discoverer.added.equals(expected), "round " + round + ": expected " + expected + " but got " + discoverer.added);
            mostThreads = Math.max(mostThreads, discoverer.threads.size());
        }
        check(mostThreads > 1, "nested jars were loaded on one thread");
        System.out.println("OK: " + expected.size() + " nested jars loaded " + ROUNDS + " times on up to " + mostThreads + " threads");
    }

    private void writeMod(int number) throws IOException {
        Path mod = folder.resolve("mod" + number);
        Path nested = Files.createDirectories(mod.resolve("META-INF/jarjar"));
        List<String> entries = new ArrayList<>();
        for (int i = 0; i < JARS_PER_MOD; i++) {
            String name = "library-" + number + "-" + i;
            writeJar(nested.resolve(name + ".jar"), name);
            expected.add(name + ".jar");
            entries.add("""
                {"identifier": {"group": "test", "artifact": "%1$s"}, "version": {"range": "[1,)", "artifactVersion": "1"},
                 "path": "META-INF/jarjar/%1$s.jar", "isObfuscated": false}""".formatted(name));
        }
        Files.writeString(nested.resolve("metadata.json"), "{\"jars\": [" + String.join(",", entries) + "]}");
        mods.add(modFile(mod));
    }

    private static void writeJar(Path file, String content) throws IOException {
        try (ZipOutputStream jar = new ZipOutputStream(Files.newOutputStream(file))) {
            jar.putNextEntry(new ZipEntry("name.txt"));
            jar.write(content.getBytes());
        }
    }

    private static IModFile modFile(Path path) {
        return (IModFile) Proxy.newProxyInstance(IModFile.class.getClassLoader(), new Class<?>[] {IModFile.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "findResource" -> path.resolve(((String[]) args[0])[0]);
                case "getFileName", "toString" -> path.getFileName().toString();
                case "getModFileInfo" -> null;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }
}
