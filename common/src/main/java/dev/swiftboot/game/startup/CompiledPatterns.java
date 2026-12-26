package dev.swiftboot.game.startup;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Cache for regexes that mods compile from strings thousands of times. */
public final class CompiledPatterns {
    // way more than there are wood types, only a mod generating new regexes would hit this
    private static final int LIMIT = 4096;
    private static final Map<String, Pattern> CACHE = new ConcurrentHashMap<>();

    private CompiledPatterns() {
    }

    public static Pattern get(String expression) {
        Pattern pattern = CACHE.get(expression);
        if (pattern == null) {
            pattern = Pattern.compile(expression);
            if (CACHE.size() < LIMIT) {
                CACHE.put(expression, pattern);
            }
        }
        return pattern;
    }
}
