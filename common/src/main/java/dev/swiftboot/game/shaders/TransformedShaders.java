package dev.swiftboot.game.shaders;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.Map;

/** Caches Iris' patched shader programs. Iris parses and prints every source again on each launch. */
public final class TransformedShaders {
    private static final String MISSING = "-";

    // sources by shader type; all types of a program are patched together
    private final StringCache texts;
    private final String version;
    private final TransformRules rules = new TransformRules();

    public TransformedShaders(Path file, String version) {
        this(new StringCache(file), version);
    }

    // for tests
    TransformedShaders(Path file, String version, long saveDelayMillis) {
        this(new StringCache(file, saveDelayMillis), version);
    }

    private TransformedShaders(StringCache texts, String version) {
        this.texts = texts;
        this.version = version;
    }

    /** Null if something not covered by the key could affect the result. */
    public String key(Map<?, ?> sources, Object parameters) {
        try {
            if (!rules.isCacheable(parameters)) {
                return null;
            }
            Fingerprint fingerprint = new Fingerprint();
            fingerprint.add(version);
            fingerprint.add(rules.settings(parameters));
            fingerprint.add(IrisSerializer.serialize(parameters));
            fingerprint.add(IrisSerializer.serialize(sources));
            return HexFormat.of().formatHex(fingerprint.finish());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    public Map<?, ?> find(String key, Map<?, ?> sources) {
        String text = texts.find(key);
        return text == null || sources.isEmpty() ? null : read(text, (Enum<?>) sources.keySet().iterator().next());
    }

    public void add(String key, Map<?, ?> result) {
        if (!(result instanceof EnumMap<?, ?>)) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (Map.Entry<?, ?> entry : result.entrySet()) {
            String source = (String) entry.getValue();
            text.append(((Enum<?>) entry.getKey()).name()).append(' ').append(source == null ? MISSING : source.length()).append('\n');
            text.append(source == null ? "" : source);
        }
        texts.add(key, text.toString());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Map<?, ?> read(String text, Enum<?> anyKind) {
        EnumMap result = new EnumMap(anyKind.getDeclaringClass());
        try {
            int position = 0;
            while (position < text.length()) {
                int space = text.indexOf(' ', position);
                int line = text.indexOf('\n', space);
                Enum kind = Enum.valueOf((Class) anyKind.getDeclaringClass(), text.substring(position, space));
                String length = text.substring(space + 1, line);
                position = line + 1;
                if (length.equals(MISSING)) {
                    result.put(kind, null);
                } else {
                    int end = position + Integer.parseInt(length);
                    result.put(kind, text.substring(position, end));
                    position = end;
                }
            }
            return result;
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            return null;
        }
    }
}
