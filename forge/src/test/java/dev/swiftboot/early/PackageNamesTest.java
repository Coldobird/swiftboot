package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;
import static dev.swiftboot.TestUtil.modJars;

import cpw.mods.jarhandling.SecureJar;
import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

public final class PackageNamesTest {
    private static final List<String> FILES = List.of(
        "Top.class", "a/One.class", "a/b/c/Two.class", "META-INF/versions/17/a/New.class", "assets/pack/text.json", "only/text.txt");

    private final PackageNames packages = new PackageNames();
    private final ExistsCheck existing = new ExistsCheck();
    private int compared;

    private PackageNamesTest() throws ReflectiveOperationException {
    }

    public static void main(String[] args) throws Throwable {
        PackageNamesTest test = new PackageNamesTest();
        for (Path mod : modJars()) {
            test.comparePackages(mod);
            test.compareExistence(mod);
        }
        Path folder = Files.createTempDirectory("packages");
        try {
            test.compareFolder(folder);
        } finally {
            deleteFolder(folder);
        }
        System.out.println("OK: same packages in " + test.compared + " mods");
    }

    private void compareFolder(Path folder) throws Throwable {
        for (String name : FILES) {
            Files.createDirectories(folder.resolve(name).getParent());
            Files.writeString(folder.resolve(name), "");
        }
        comparePackages(folder);
        Path inMod = SecureJar.from(folder).getPath("a");
        check(folder.resolve("a").equals(packages.folderOf(new Object[] {inMod})), "the folder of a mod was not found");
        check(packages.folderOf(new Object[] {SecureJar.from(folder).getPath("missing")}) == null, "a missing folder was found");
        check(existing.mayExist(folder.resolve("a/One.class")) && !existing.mayExist(folder.resolve("a/Two.class")), "files on the disk");
    }

    private void comparePackages(Path mod) throws Throwable {
        Set<String> original = SecureJar.from(mod).getPackages();
        Object found = packages.of(new Object[] {SecureJar.from(mod)});
        check(original.equals(found), mod + ": " + found + " instead of " + original);
        compared++;
    }

    private void compareExistence(Path mod) throws IOException {
        try (FileSystem zip = FileSystems.newFileSystem(mod); Stream<Path> files = Files.walk(zip.getPath("/"))) {
            for (Path file : files.limit(200).toList()) {
                for (Path path : List.of(file, file.resolve("missing"), zip.getPath("/").relativize(file))) {
                    check(existing.mayExist(path) == Files.exists(path), path + " in " + mod);
                }
            }
        }
    }
}
