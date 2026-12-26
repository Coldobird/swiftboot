package dev.swiftboot.game.shaders;

import com.google.common.collect.ImmutableList;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Caches shader sources after Oculus' preprocessor, which runs twice per launch for every program. */
public final class PreprocessedShaders {
    // separator in toString() of Oculus' macro record
    private static final String MACRO_VALUE = ", value=";

    public record Output(String header, String body) {
    }

    private record HashedMacros(Iterable<?> macros, byte[] hash) {
    }

    private final StringCache texts;
    private final String version;
    private volatile HashedMacros lastMacros;

    public PreprocessedShaders(Path file, String version) {
        this(new StringCache(file), version);
    }

    // for tests
    PreprocessedShaders(Path file, String version, long saveDelayMillis) {
        this(new StringCache(file, saveDelayMillis), version);
    }

    private PreprocessedShaders(StringCache texts, String version) {
        this.texts = texts;
        this.version = version;
    }

    public Output find(String key) {
        String text = texts.find(key);
        int separator = text == null ? -1 : text.indexOf('\0');
        return separator < 0 ? null : new Output(text.substring(0, separator), text.substring(separator + 1));
    }

    /** Oculus strips null characters from sources, so \0 is a safe separator. */
    public void add(String key, Output output) {
        texts.add(key, output.header + '\0' + output.body);
    }

    public String key(String source, Iterable<?> macros) {
        Fingerprint digest = new Fingerprint();
        digest.add(hash(macros));
        digest.add(source);
        digest.add(version);
        return HexFormat.of().formatHex(digest.finish());
    }

    // all programs of a shader pack share one list of several hundred macros
    private byte[] hash(Iterable<?> macros) {
        HashedMacros last = lastMacros;
        if (last != null && last.macros == macros) {
            return last.hash;
        }
        Fingerprint digest = new Fingerprint();
        normalize(macros).forEach(macro -> digest.add(macro));
        byte[] hash = digest.finish();
        if (macros instanceof ImmutableList<?>) {
            lastMacros = new HashedMacros(macros, hash);
        }
        return hash;
    }

    // Oculus lists the biomes in a different order every launch. Order doesn't matter as long as the last definition
    // of a name wins.
    private static Collection<String> normalize(Iterable<?> macros) {
        List<String> texts = new ArrayList<>();
        Map<String, String> byName = new TreeMap<>();
        for (Object macro : macros) {
            String text = macro.toString();
            texts.add(text);
            int end = text.indexOf(MACRO_VALUE);
            if (end > 0) {
                byName.put(text.substring(0, end), text);
            }
        }
        boolean allParsed = texts.stream().allMatch(text -> text.contains(MACRO_VALUE));
        return allParsed ? byName.values() : texts;
    }
}
