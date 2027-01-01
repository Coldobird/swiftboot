package dev.swiftboot.early;

import java.io.File;
import java.nio.file.FileSystemException;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Keeps private details such as user names and paths out of the log. */
final class SafeText {
    private static final int MAX_CAUSES = 4;
    private static final int MAX_CALLS = 12;
    private static final int MAX_LENGTH = 300;
    // the rest of the line can belong to the path, folders can contain spaces
    private static final Pattern PATH = Pattern.compile("([A-Za-z]:[\\\\/]|\\\\\\\\|(?<![\\w.])/(?=[^/\\s]+/)|~/).*");
    private static final String UNKNOWN_NAME = "unnamed";

    private final Pattern user;

    SafeText() {
        String names = Stream.of(System.getProperty("user.name", ""), new File(System.getProperty("user.home", "")).getName())
            .filter(name -> name.length() > 2).distinct().map(Pattern::quote).collect(Collectors.joining("|"));
        user = names.isEmpty() ? null : Pattern.compile("(?<![\\p{L}\\p{N}])(" + names + ")(?![\\p{L}\\p{N}])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    String clean(String line) {
        String text = PATH.matcher(line.replaceAll("\\p{Cntrl}", " ")).replaceAll("[path]");
        text = user == null ? text : user.matcher(text).replaceAll("[user]");
        return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) + "..." : text;
    }

    /** Mods can name a thread after a server. Java's shared workers are "ForkJoinPool.commonPool-worker-1". */
    String threadName(String name) {
        return name.replaceFirst("^ForkJoinPool\\.", "").matches(".*\\w[.:]\\w.*") ? UNKNOWN_NAME : name(name);
    }

    /** A name another program chose. */
    String name(String name) {
        return name.matches("[\\w #.:()+-]{1,60}") ? clean(name) : UNKNOWN_NAME;
    }

    /** The error with its causes and where they happened. Leaves out messages that can contain anything. */
    String describe(Throwable error) {
        StringBuilder text = new StringBuilder();
        Throwable current = error;
        for (int i = 0; i < MAX_CAUSES && current != null; i++) {
            String message = message(current);
            text.append(i == 0 ? "" : "\n    caused by ").append(current.getClass().getName()).append(message == null ? "" : ": " + clean(message));
            for (StackTraceElement call : List.of(current.getStackTrace()).subList(0, Math.min(MAX_CALLS, current.getStackTrace().length))) {
                text.append("\n        at ").append(clean(call.getClassName() + "." + call.getMethodName() + ":" + call.getLineNumber()));
            }
            current = current.getCause();
        }
        return text.toString();
    }

    // only messages Java or Windows writes itself, about code or the reason
    private static String message(Throwable error) {
        if (error instanceof FileSystemException file) {
            return file.getReason();
        }
        String message = error.getMessage();
        if (message == null) {
            return null;
        }
        if (error instanceof UnsatisfiedLinkError) {
            int reason = message.lastIndexOf(".dll: ");
            return reason < 0 ? null : message.substring(reason + ".dll: ".length());
        }
        if (error instanceof ExceptionInInitializerError || error instanceof BootstrapMethodError) {
            // has the message of its cause, whatever that is
            return null;
        }
        boolean aboutCode = error instanceof LinkageError || error instanceof ClassNotFoundException || error instanceof NoSuchMethodException
            || error instanceof NoSuchFieldException;
        return aboutCode ? message.lines().findFirst().orElse(null) : null;
    }
}
