package dev.swiftboot.fabric.loading;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;

/** The next start gets exactly what was kept, or nothing. */
public final class ChangedClassesTest {
    private final Path file;

    private ChangedClassesTest(Path file) {
        this.file = file;
    }

    public static void main(String[] arguments) throws IOException {
        Path folder = Files.createTempDirectory("changed-classes");
        try {
            new ChangedClassesTest(folder.resolve("changed.bin")).run();
        } finally {
            deleteFolder(folder);
        }
        System.out.println("OK: changed classes are kept, and not used for other mods or from a damaged file");
    }

    private void run() throws IOException {
        check(read("mods") == ChangedClasses.NONE, "classes without a file");
        new ChangedClasses("mixins", Map.of("a.B", new byte[] {1, 2, 3}, "a.Empty", new byte[0]), Map.of("a.B$1", new byte[] {4}), Set.of("x.Creator")).write(file, "mods");
        ChangedClasses kept = read("mods");
        check(kept.signature().equals("mixins") && kept.variableClasses().equals(Set.of("x.Creator")), "different details");
        check(kept.classes().size() == 2 && Arrays.equals(kept.classes().get("a.B"), new byte[] {1, 2, 3}) && kept.classes().get("a.Empty").length == 0, "different classes");
        check(kept.generated().size() == 1 && Arrays.equals(kept.generated().get("a.B$1"), new byte[] {4}), "different generated classes");
        check(read("other mods") == ChangedClasses.NONE, "used the classes of other mods");

        byte[] content = Files.readAllBytes(file);
        for (int length = 0; length < content.length; length++) {
            Files.write(file, Arrays.copyOf(content, length));
            check(read("mods") == ChangedClasses.NONE, "used a file cut after " + length + " bytes");
        }
        content[content.length / 2]++;
        Files.write(file, content);
        check(read("mods") == ChangedClasses.NONE, "used a damaged file");
    }

    private ChangedClasses read(String mods) {
        return ChangedClasses.read(file, mods);
    }
}
