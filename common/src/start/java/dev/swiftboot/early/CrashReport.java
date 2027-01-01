package dev.swiftboot.early;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The report Java writes when it crashes, "hs_err_pid1234.log". The whole file has the launch arguments with the login
 * token, so this only picks lines it knows.
 */
final class CrashReport {
    private static final int MAX_SIZE = 8 << 20;
    private static final int MAX_CALLS = 60;
    // what went wrong, and where
    private static final List<Pattern> DETAILS = List.of(
        Pattern.compile("#\\s+((?:EXCEPTION_|SIG)\\w+ \\(0x\\w+\\)) at pc=.*"),
        Pattern.compile("#\\s+(Internal Error \\([\\w.]+:\\d+\\)).*"),
        Pattern.compile("#\\s+((?:guarantee|assert|fatal error|Error: )[^\\\\/]*)"),
        Pattern.compile("# (There is insufficient memory for the Java Runtime Environment to continue\\.)"),
        Pattern.compile("# (?:JRE|Java VM): (.*)"),
        Pattern.compile("(siginfo: (?:EXCEPTION_|si_signo)[\\w :(),]*)"),
        Pattern.compile(".*(elapsed time: [\\d.]+ seconds).*"),
        Pattern.compile("(Memory: \\w+ page, [\\w ,()-]*)"));
    private static final Pattern THREAD = Pattern.compile("Current thread (?:\\(\\w+\\)|is native thread)(?::\\s+\\w+ \"([^\"]*)\".*)?");
    private static final Pattern CALL = Pattern.compile("([CVvjJAM] {1,2}[\\[\\w].*)");
    private static final Pattern LIBRARY = Pattern.compile("0x\\w+ - 0x\\w+\\s+.*[\\\\/]([^\\\\/]+)");

    private final Path file;
    private final SafeText safe;

    CrashReport(Path file, SafeText safe) {
        this.file = file;
        this.safe = safe;
    }

    boolean exists() {
        return Files.isRegularFile(file);
    }

    List<String> usefulLines() throws IOException {
        byte[] content;
        try (var input = Files.newInputStream(file)) {
            content = input.readNBytes(MAX_SIZE);
        }
        List<String> useful = new ArrayList<>();
        Set<String> libraries = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        int calls = 0;
        for (String line : (Iterable<String>) new String(content, StandardCharsets.UTF_8).lines()::iterator) {
            Matcher thread = THREAD.matcher(line);
            Matcher library = LIBRARY.matcher(line);
            if (thread.matches()) {
                useful.add("Thread: " + (thread.group(1) == null ? "native" : safe.threadName(thread.group(1))));
            } else if (library.matches()) {
                libraries.add(safe.name(library.group(1)));
            } else if (CALL.matcher(line).matches() && calls < MAX_CALLS) {
                calls++;
                useful.add(safe.clean(line));
            } else {
                DETAILS.stream().map(detail -> detail.matcher(line)).filter(Matcher::matches).findFirst()
                    .ifPresent(detail -> useful.add(safe.clean(detail.group(1))));
            }
        }
        if (!libraries.isEmpty()) {
            useful.add("Loaded DLLs: " + String.join(", ", libraries));
        }
        return useful;
    }
}
