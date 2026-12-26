package dev.swiftboot.game.shaders;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.transform.Parameters;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;

public final class TransformedShadersTest {
    private enum Kind { VERTEX, GEOMETRY, FRAGMENT }

    // not an Iris class, so it can't be serialized
    private static final class ForeignParameters {
        public final Kind patch = Kind.VERTEX;
    }

    public static void main(String[] args) throws Exception {
        Path folder = Files.createTempDirectory("transformed");
        try {
            new TransformedShadersTest().run(folder.resolve("cache/transformed.bin"));
        } finally {
            deleteFolder(folder);
        }
    }

    private void run(Path file) throws Exception {
        List<Map<Kind, String>> programs = List.of(
            program("void main() { }\n", null, "FRAGMENT 3\nabc"), program("", "\n\n", "- \u00e9 \ud83d\ude00"), new EnumMap<>(Kind.class));
        Map<Kind, String> sources = program("a", null, "b");
        TransformedShaders first = new TransformedShaders(file, "mods", 1_000);
        for (int i = 0; i < programs.size(); i++) {
            first.add("program " + i, programs.get(i));
        }
        checkFound(programs, sources, first);
        for (int i = 0; i < 300 && !Files.exists(file); i++) {
            Thread.sleep(100);
        }
        checkFound(programs, sources, new TransformedShaders(file, "mods"));
        check(first.find("unknown", sources) == null, "an unknown program was found");
        check(first.key(sources, new ForeignParameters()) == null, "foreign parameters have a key");
        checkKeys(file, sources);
        System.out.println("TransformedShadersTest: " + programs.size() + " programs");
    }

    // everything that affects the result must be in the key
    private static void checkKeys(Path file, Map<Kind, String> sources) {
        TransformedShaders shaders = new TransformedShaders(file, "mods");
        String key = shaders.key(sources, new Parameters(Parameters.Patch.VANILLA, false));
        check(key != null, "known parameters have no key");
        String again = new TransformedShaders(file, "mods").key(new EnumMap<>(sources), new Parameters(Parameters.Patch.VANILLA, false));
        check(key.equals(again), "the same program has another key");
        Set<String> keys = new HashSet<>(List.of(key));
        check(keys.add(shaders.key(program("a", null, "c"), new Parameters(Parameters.Patch.VANILLA, false))), "other sources");
        check(keys.add(shaders.key(sources, new Parameters(Parameters.Patch.COMPOSITE, false))), "other kind of program");
        check(keys.add(shaders.key(sources, new Parameters(Parameters.Patch.VANILLA, true))), "other parameters");
        check(keys.add(new TransformedShaders(file, "other mods").key(sources, new Parameters(Parameters.Patch.VANILLA, false))), "other mods");
        Iris.getIrisConfig().setDebugEnabled(true);
        check(keys.add(shaders.key(sources, new Parameters(Parameters.Patch.VANILLA, false))), "debug options");
        Iris.getIrisConfig().setDebugEnabled(false);
        WorldRenderingSettings.INSTANCE.setSeparateAo(true);
        check(keys.add(shaders.key(sources, new Parameters(Parameters.Patch.VANILLA, false))), "settings of the world");
        WorldRenderingSettings.INSTANCE.setSeparateAo(false);
    }

    private static void checkFound(List<Map<Kind, String>> programs, Map<Kind, String> sources, TransformedShaders shaders) {
        for (int i = 0; i < programs.size(); i++) {
            check(programs.get(i).equals(shaders.find("program " + i, sources)), "program " + i + " changed");
        }
    }

    private static Map<Kind, String> program(String vertex, String geometry, String fragment) {
        Map<Kind, String> program = new EnumMap<>(Kind.class);
        program.put(Kind.VERTEX, vertex);
        program.put(Kind.GEOMETRY, geometry);
        program.put(Kind.FRAGMENT, fragment);
        return program;
    }
}
