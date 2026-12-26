package dev.swiftboot.agent;

import static dev.swiftboot.TestUtil.modJars;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CharStreams;
import org.objectweb.asm.Type;

/** Loads the access transformers of real mods with and without the patch. */
public final class AccessListTest {
    private static final String PACKAGE = "net.neoforged.accesstransformer.parser.";
    private static final String LIST = PACKAGE + "AccessTransformerList";

    private final Class<?> type;
    private final Object list;
    private long nanos;

    private AccessListTest(Class<?> type) throws ReflectiveOperationException {
        this.type = type;
        this.list = type.getConstructor().newInstance();
    }

    public static void main(String[] args) throws Exception {
        System.getProperties().put(AccessListPatch.HOOK, new AccessTargets());
        List<String> files = modFiles();
        files.add("public net.minecraft.Example field # first\nprotected net.minecraft.Example\n");
        files.add("public-f net.minecraft.Example field\npublic net.minecraft.Example\npublic net.minecraft.Example <init>(ILjava/lang/String;)V\n");
        files.add("");
        // package-private access, so these need the same class loader
        PatchedClasses patched = new PatchedClasses(Map.of(
            LIST, new AccessListPatch(),
            PACKAGE + "AtParserErrorListener", node -> true,
            PACKAGE + "AccessTransformVisitor", node -> true));
        AccessListTest original = new AccessListTest(Class.forName(LIST));
        AccessListTest changed = new AccessListTest(Class.forName(LIST, true, patched));
        int entries = 0;
        for (int i = 0; i < files.size(); i++) {
            original.load(files.get(i), "file " + i);
            changed.load(files.get(i), "file " + i);
            // full comparison is slow, so only sample the early files
            if (i % 40 == 0 || i > files.size() - 4) {
                entries = original.compare(changed);
            }
        }
        String conflict = "public+f net.minecraft.Example field\npublic-f net.minecraft.Example field\n";
        if (!original.failure(conflict).equals(changed.failure(conflict))) {
            throw new AssertionError("a conflict is reported differently");
        }
        System.out.printf("OK: %d entries of %d files are the same. original %d ms, patched %d ms%n",
            entries, files.size(), original.nanos / 1_000_000, changed.nanos / 1_000_000);
    }

    private static List<String> modFiles() throws Exception {
        List<String> files = new ArrayList<>();
        for (Path jar : modJars()) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                for (ZipEntry entry : zip.stream().filter(entry -> entry.getName().matches("META-INF/.*accesstransformer.*\\.cfg")).toList()) {
                    files.add(new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8));
                }
            }
        }
        return files;
    }

    private void load(String text, String name) throws Exception {
        long start = System.nanoTime();
        type.getMethod("loadAT", CharStream.class).invoke(list, CharStreams.fromString(text, name));
        nanos += System.nanoTime() - start;
    }

    private String failure(String text) {
        try {
            load(text, "conflict");
            return "none";
        } catch (Exception error) {
            return error.getCause().toString();
        }
    }

    private int compare(AccessListTest other) throws Exception {
        if (!targets().equals(other.targets())) {
            throw new AssertionError("other classes");
        }
        Map<String, Set<String>> entries = entries();
        if (!entries.equals(other.entries())) {
            throw new AssertionError("other entries");
        }
        for (Type target : targets().stream().limit(200).toList()) {
            if (!forTarget(target).equals(other.forTarget(target))) {
                throw new AssertionError("other entries for " + target);
            }
        }
        return entries.values().stream().mapToInt(Set::size).sum();
    }

    @SuppressWarnings("unchecked")
    private Set<Type> targets() throws Exception {
        return (Set<Type>) type.getMethod("getTargets").invoke(list);
    }

    private Map<String, Set<String>> entries() throws Exception {
        Map<String, Set<String>> found = new TreeMap<>();
        ((Map<?, ?>) type.getMethod("getAccessTransformers").invoke(list)).forEach((name, changes) -> found.put((String) name, texts((List<?>) changes)));
        return found;
    }

    private Map<String, Set<String>> forTarget(Type target) throws Exception {
        Map<String, Set<String>> found = new TreeMap<>();
        ((Map<?, ?>) type.getMethod("getTransformersForTarget", Type.class).invoke(list, target))
            .forEach((kind, changes) -> found.put(kind.toString(), texts(((Map<?, ?>) changes).entrySet())));
        return found;
    }

    private static Set<String> texts(Iterable<?> changes) {
        Set<String> texts = new TreeSet<>();
        changes.forEach(change -> texts.add(change.toString()));
        return texts;
    }
}
