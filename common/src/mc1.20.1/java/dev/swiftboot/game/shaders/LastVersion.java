package dev.swiftboot.game.shaders;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds a shader's #version line. Iris' and Oculus' regex scans the whole source and backtracks. */
public final class LastVersion {
    // greedy, so they end up with the last #version
    public static final String EXPRESSION = "^.*#version\\s+(\\d+)";
    private static final String DIRECTIVE = "#version";
    private static final Pattern WITH_NUMBER = Pattern.compile("#version\\s+\\d+");

    private LastVersion() {
    }

    /** Last #version line, or the whole source if there is none. */
    public static String in(String source) {
        for (int start = source.lastIndexOf(DIRECTIVE); start >= 0; start = source.lastIndexOf(DIRECTIVE, start - 1)) {
            Matcher directive = WITH_NUMBER.matcher(source).region(start, source.length());
            if (directive.lookingAt()) {
                return directive.group();
            }
        }
        return source;
    }
}
