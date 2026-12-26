package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;
import static dev.swiftboot.TestUtil.modJars;

import cpw.mods.cl.JarModuleFinder;
import cpw.mods.jarhandling.SecureJar;
import java.io.IOException;
import java.lang.module.ModuleReader;
import java.lang.module.ModuleReference;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Both all mods and the ones ResourceIndex returns must have the same files. */
public final class ResourceIndexTest {
    private static final int NAMES_PER_JAR = 12;
    private final List<ModuleReference> modules = new ArrayList<>();
    private final Set<String> names = new LinkedHashSet<>(List.of(
        "pack.mcmeta", "META-INF/MANIFEST.MF", "META-INF/neoforge.mods.toml", "META-INF", "assets", "assets/minecraft", "assets/minecraft/",
        "/pack.mcmeta", "a/../pack.mcmeta", "./pack.mcmeta", "assets//minecraft", "missing.refmap.json", "data/none/missing.json", ""));

    public static void main(String[] args) throws Exception {
        ResourceIndexTest test = new ResourceIndexTest();
        for (Path jar : modJars()) {
            test.add(jar);
        }
        test.compare();
        findsFilesAddedToFolders();
    }

    // mods in a folder can change, even subfolders created after the first lookup have to be found
    private static void findsFilesAddedToFolders() throws Exception {
        Path temporary = Files.createTempDirectory("swiftboot");
        try {
            Path folder = Files.createDirectories(temporary.resolve("foldermod"));
            Files.writeString(folder.resolve("pack.mcmeta"), "{}");
            Collection<?> modules = List.copyOf(JarModuleFinder.of(SecureJar.from(folder)).findAll());
            ResourceIndex index = new ResourceIndex();
            index.apply(modules, "pack.mcmeta");
            Files.createDirectory(folder.resolve("added"));
            Files.writeString(folder.resolve("added/later.txt"), "");
            check(find(index.apply(modules, "added/later.txt"), "added/later.txt").size() == 1, "a file added to a folder is not found");
        } finally {
            deleteFolder(temporary);
        }
    }

    private void add(Path file) throws IOException {
        modules.addAll(JarModuleFinder.of(SecureJar.from(file)).findAll());
        try (ZipFile zip = new ZipFile(file.toFile())) {
            List<? extends ZipEntry> entries = Collections.list(zip.entries());
            for (int i = 0; i < NAMES_PER_JAR && !entries.isEmpty(); i++) {
                names.add(entries.get(i * entries.size() / NAMES_PER_JAR).getName());
            }
            entries.stream().map(ZipEntry::getName).filter(name -> name.indexOf('/') < 0).forEach(names::add);
            // multi-release files that newer Java versions see under another name
            entries.stream().map(ZipEntry::getName).filter(name -> name.matches("META-INF/versions/.+/.+"))
                .limit(NAMES_PER_JAR).forEach(name -> names.add(name.split("/", 4)[3]));
        }
    }

    private void compare() throws Exception {
        ResourceIndex index = new ResourceIndex();
        long found = 0;
        long searched = 0;
        for (String name : names) {
            List<URI> everywhere = find(modules, name);
            Collection<?> relevant = index.apply(modules, name);
            if (!everywhere.equals(find(relevant, name))) {
                throw new AssertionError(name + " is in " + everywhere);
            }
            found += everywhere.size();
            searched += relevant.size();
        }
        // a few mods sharing few folders says little, so only count lookups in mods that don't have the file
        long total = (long) names.size() * modules.size();
        check(searched - found <= (total - found) / 4, (searched - found) + " useless lookups");
        System.out.printf("OK: %d names in %d mods, %d found with %d lookups instead of %d%n", names.size(), modules.size(), found, searched, total);
    }

    private static List<URI> find(Collection<?> modules, String name) throws IOException {
        List<URI> found = new ArrayList<>();
        for (Object module : modules) {
            try (ModuleReader reader = ((ModuleReference) module).open()) {
                reader.find(name).ifPresent(found::add);
            }
        }
        return found;
    }
}
