package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes what happens during the start to "logs/swiftboot.log", for bug reports. Every line is written at once, so the
 * file is complete after a crash. The log of a start that didn't finish is kept until another one doesn't.
 *
 * <p>Players post this file, see {@link SafeText} for what it leaves out.
 */
public final class StartLog {
    private static final String FINISHED = "Start finished";
    private static final String PROCESS = "Process ";
    private static final Pattern PROCESS_LINE = Pattern.compile("^[^\\n]*\\] " + PROCESS + "(\\d+)$", Pattern.MULTILINE);
    private static final Pattern FINISHED_LINE = Pattern.compile("^[^\\n]*\\] " + FINISHED + "$", Pattern.MULTILINE);
    private static final int MAX_PROBLEMS = 30;

    private final Path game;
    private final Path current;
    private final Path unfinished;
    private final SafeText safe = new SafeText();
    private final long started;
    private final AtomicInteger problems = new AtomicInteger();
    private final Set<String> knownLibraries = new HashSet<>();
    private OutputStream output;

    private StartLog(Path game) {
        this.game = game;
        current = game.resolve("logs/swiftboot.log");
        unfinished = game.resolve("logs/swiftboot-unfinished.log");
        started = ProcessHandle.current().info().startInstant().map(time -> time.toEpochMilli()).orElseGet(System::currentTimeMillis);
    }

    /** Everything passed to {@link Log} from now on goes to the file. {@code versions} names Swiftboot and the mod loader. */
    public static StartLog begin(Path game, String versions) {
        StartLog log = new StartLog(game);
        try {
            log.open();
        } catch (IOException | RuntimeException e) {
            Log.problem("Could not write the log", e);
            return log;
        }
        Log.write(versions);
        Log.write(PROCESS + ProcessHandle.current().pid());
        log.describeComputer();
        return log;
    }

    private void open() throws IOException {
        Files.createDirectories(current.getParent());
        keepUnfinished();
        Files.deleteIfExists(current);
        // appends each line with a single call, so threads don't have to wait for each other
        output = new FileOutputStream(current.toFile(), true);
        Hooks.put(Hooks.LOG, (BiConsumer<String, Throwable>) this::write);
        Hooks.put(Hooks.REPORT, (Supplier<String>) this::report);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> Log.write("Java is closing"), "Swiftboot log"));
    }

    private void keepUnfinished() throws IOException {
        String last = AtomicFiles.readOrEmpty(current);
        if (last.isEmpty()) {
            return;
        }
        Matcher process = PROCESS_LINE.matcher(last);
        CrashReport crash = process.find() ? new CrashReport(game.resolve("hs_err_pid" + process.group(1) + ".log"), safe) : null;
        boolean crashed = crash != null && crash.exists();
        if (!crashed && FINISHED_LINE.matcher(last).find()) {
            return;
        }
        Files.move(current, unfinished, StandardCopyOption.REPLACE_EXISTING);
        if (crashed) {
            Files.writeString(unfinished, "\nFrom Java's crash report:\n" + describe(crash) + "\n", StandardOpenOption.APPEND);
        }
    }

    private String describe(CrashReport crash) {
        try {
            return String.join("\n", crash.usefulLines());
        } catch (IOException e) {
            return "could not read it: " + safe.describe(e);
        }
    }

    private void write(String message, Throwable error) {
        if (error != null && problems.incrementAndGet() > MAX_PROBLEMS) {
            return;
        }
        String time = String.format(Locale.ROOT, "%8.3f", (System.currentTimeMillis() - started) / 1000.0);
        String line = time + " [" + safe.threadName(Thread.currentThread().getName()) + "] " + safe.clean(message)
            + (error == null ? "" : ": " + safe.describe(error)) + "\n";
        try {
            output.write(line.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            // the disk is full, nothing would get better by reporting it
        }
    }

    private void describeComputer() {
        Log.write("Java " + System.getProperty("java.runtime.version") + " from " + System.getProperty("java.vendor") + ", up to "
            + (Runtime.getRuntime().maxMemory() >> 20) + " MB");
        Log.write(System.getProperty("os.name") + " " + System.getProperty("os.version") + " " + System.getProperty("os.arch") + ", "
            + Runtime.getRuntime().availableProcessors() + " processors");
    }

    /** What only native code can find out. Call this after loading it. */
    public void describeWindows() {
        NativeCode.graphicsCards().forEach(card -> Log.write("Graphics card: " + card));
        writeNewLibraries();
    }

    /** Also lists DLLs that were loaded since the last step, overlays and virus scanners add theirs. */
    public void step(String name) {
        Log.write(name);
        writeNewLibraries();
    }

    /** Writes the graphics card the game uses, then runs {@code next}. */
    public void whenMenuShows(Runnable next) {
        Hooks.put(Hooks.GRAPHICS, (Consumer<String>) card -> {
            step("Main menu shows on " + card);
            next.run();
        });
    }

    public void finish() {
        step(FINISHED);
    }

    private synchronized void writeNewLibraries() {
        List<String> added = NativeCode.libraries().stream().filter(knownLibraries::add).toList();
        // short lines, long ones get cut
        StringBuilder line = new StringBuilder();
        for (String library : added) {
            if (line.length() + library.length() > 200) {
                Log.write("DLLs: " + line);
                line.setLength(0);
            }
            line.append(line.isEmpty() ? "" : ", ").append(safe.name(library));
        }
        if (!line.isEmpty()) {
            Log.write("DLLs: " + line);
        }
    }

    private String report() {
        try {
            String failed = AtomicFiles.readOrEmpty(unfinished);
            return "This start:\n" + AtomicFiles.readOrEmpty(current) + (failed.isEmpty() ? "" : "\nLast start that did not finish:\n" + failed);
        } catch (IOException e) {
            Log.problem("Could not read the log", e);
            return "";
        }
    }
}
