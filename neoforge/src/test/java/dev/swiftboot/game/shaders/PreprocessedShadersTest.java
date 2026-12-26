package dev.swiftboot.game.shaders;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;

import com.google.common.collect.ImmutableList;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.anarres.cpp.DefaultPreprocessorListener;
import org.anarres.cpp.Feature;
import org.anarres.cpp.LexerException;
import org.anarres.cpp.Preprocessor;
import org.anarres.cpp.Source;
import org.anarres.cpp.StringLexerSource;
import org.anarres.cpp.Token;

public final class PreprocessedShadersTest {
    record StringPair(String key, String value) {
    }

    private static final class Listener extends DefaultPreprocessorListener implements CollectedLines {
        private final StringBuilder lines = new StringBuilder();

        @Override
        public void handleWarning(Source source, int line, int column, String message) throws LexerException {
            lines.append(message).append('\n');
        }

        @Override
        public String swiftboot$get() {
            return lines.toString();
        }

        @Override
        public void swiftboot$restore(String known) {
            lines.append(known);
        }
    }

    private boolean firstToken;
    private int preprocessed;

    public static void main(String[] args) throws Exception {
        Path folder = Files.createTempDirectory("shaders");
        try {
            new PreprocessedShadersTest().run(folder.resolve("cache/shaders.bin"), sources(args));
        } finally {
            deleteFolder(folder);
        }
    }

    // uses a few short sources if no folder is given
    private static List<String> sources(String[] args) throws IOException {
        if (args.length == 0) {
            return List.of(
                "#warning version 330 core\n#define A 2\n#if A > ONE && defined(BIOME_X)\nfloat x = A;\n#else\nint y;\n#endif\n// \u00e9 kept comment",
                "",
                "\n",
                "#ifdef MISSING\n#warning unseen\n#endif\nvoid main() { }",
                "#warning extension a : enable\n#warning extension b : enable\nONE TWICE");
        }
        try (Stream<Path> files = Files.list(Path.of(args[0]))) {
            return files.map(file -> {
                try {
                    return Files.readString(file);
                } catch (IOException error) {
                    throw new UncheckedIOException(error);
                }
            }).toList();
        }
    }

    private void run(Path file, List<String> sources) throws Exception {
        List<StringPair> macros = new ArrayList<>(List.of(new StringPair("ONE", "7"), new StringPair("BIOME_X", "3"),
            new StringPair("TWICE", "1"), new StringPair("ONE", "1"), new StringPair("TWICE", "2, value=2"), new StringPair("BIOME_Y", "")));
        List<String> expected = new ArrayList<>();
        for (String source : sources) {
            expected.add(preprocess(source, macros, null));
        }
        // only this one writes early, another could overwrite a file corrupted below
        PreprocessedShaders first = new PreprocessedShaders(file, "mods 1", 1_000);
        checkAll(sources, macros, first, expected, sources.size(), "first launch");
        checkAll(sources, macros, first, expected, 0, "same sources again in the same launch");
        waitFor(file);

        List<StringPair> shuffled = new ArrayList<>(macros.subList(2, macros.size()));
        Collections.shuffle(shuffled, new Random(5));
        shuffled.addAll(0, macros.subList(0, 2));
        // the last definition of a name has to stay last
        shuffled.removeIf(macro -> macro.value.equals("1") && macro.key.equals("TWICE"));
        shuffled.add(0, new StringPair("TWICE", "1"));
        checkAll(sources, shuffled, new PreprocessedShaders(file, "mods 1"), expected, 0, "second launch, other order");
        checkAll(sources, macros, new PreprocessedShaders(file, "mods 2"), expected, sources.size(), "other mods");
        List<StringPair> changed = new ArrayList<>(macros);
        changed.add(new StringPair("ONE", "5"));
        List<String> changedExpected = new ArrayList<>();
        for (String source : sources) {
            changedExpected.add(preprocess(source, changed, null));
        }
        checkAll(sources, changed, new PreprocessedShaders(file, "mods 1"), changedExpected, sources.size(), "other macro value");

        byte[] intact = Files.readAllBytes(file);
        List<byte[]> damaged = new ArrayList<>(List.of(new byte[0], new byte[3], new byte[intact.length], "text".getBytes(StandardCharsets.UTF_8),
            Arrays.copyOf(intact, intact.length / 2), Arrays.copyOf(intact, intact.length + 9)));
        for (int position : new int[]{0, 5, 12, 15, 17, intact.length / 2, intact.length - 1}) {
            byte[] flipped = intact.clone();
            flipped[position] ^= 0x55;
            damaged.add(flipped);
        }
        for (byte[] content : damaged) {
            Files.write(file, content);
            checkAll(sources, macros, new PreprocessedShaders(file, "mods 1"), expected, -1, "damaged file");
        }
        Files.delete(file);
        Files.createDirectory(file);
        checkAll(sources, macros, new PreprocessedShaders(file, "mods 1"), expected, sources.size(), "a folder in place of the file");
        System.out.println("PreprocessedShadersTest: " + sources.size() + " sources, " + damaged.size() + " damaged files");
    }

    private void checkAll(List<String> sources, List<StringPair> macros, PreprocessedShaders shaders, List<String> expected, int runs,
        String when) throws Exception {
        preprocessed = 0;
        ImmutableList<StringPair> shared = ImmutableList.copyOf(macros);
        for (int i = 0; i < sources.size(); i++) {
            check(preprocess(sources.get(i), shared, shaders).equals(expected.get(i)), when + ": other result for source " + i);
        }
        check(runs < 0 || preprocessed == runs, when + ": preprocessed " + preprocessed + " instead of " + runs);
    }

    private String preprocess(String source, List<StringPair> macros, PreprocessedShaders shaders) throws Exception {
        Listener listener = new Listener();
        Preprocessor preprocessor = new Preprocessor();
        for (StringPair macro : macros) {
            preprocessor.addMacro(macro.key(), macro.value());
        }
        preprocessor.setListener(listener);
        preprocessor.addInput(new StringLexerSource(source, true) {
            @Override
            public Token token() throws IOException, LexerException {
                if (firstToken) {
                    firstToken = false;
                    preprocessed++;
                }
                return super.token();
            }
        });
        firstToken = shaders != null;
        preprocessor.addFeature(Feature.KEEPCOMMENTS);
        PreprocessorRun run = shaders == null ? null : new PreprocessorRun(shaders, source, macros);
        StringBuilder result = new StringBuilder();
        Token token = next(preprocessor, run);
        while (token != null && token.getType() != Token.EOF) {
            result.append(token.getText());
            token = next(preprocessor, run);
        }
        return listener.swiftboot$get() + "|" + result;
    }

    private static Token next(Preprocessor preprocessor, PreprocessorRun run) throws Exception {
        return run == null ? preprocessor.token() : run.next(preprocessor);
    }

    // the file is written in the background once no new source was added for a while
    private static void waitFor(Path file) throws InterruptedException {
        for (int i = 0; i < 300 && !Files.exists(file); i++) {
            Thread.sleep(100);
        }
        check(Files.exists(file), "the cache was written");
    }
}
