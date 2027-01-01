package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;

import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Puts private details everywhere the log gets its content from, and checks that none of them come out. */
public final class StartLogTest {
    private static final String UNFINISHED = "Last start that did not finish";
    private static final String USER = "Zoë Quill";
    private static final String TOKEN = "eyJhbGciOiJIUzI1NiJ9.c2VjcmV0";
    private static final String HOME = "C:\\Users\\" + USER;
    private static final List<String> SECRETS = List.of("Quill", "Zo", TOKEN, "Users", "home/", "PlayerOne", "secret-server.net", "MY_PASSWORD", "deadbeef", "Private");

    private enum End { CRASH, CLOSED_WHILE_LOADING, IN_THE_MENU }

    private final Path game;

    private StartLogTest(Path game) {
        this.game = game;
    }

    /** With arguments, it's one start of the game. Every start needs its own process like in reality. */
    public static void main(String[] args) throws Exception {
        if (args.length > 0) {
            System.setProperty("user.name", USER);
            System.setProperty("user.home", HOME);
            new StartLogTest(Path.of(args[0])).play(End.valueOf(args[1]));
            return;
        }
        Path game = Files.createTempDirectory("startlog");
        try {
            new StartLogTest(game).run();
        } finally {
            deleteFolder(game);
        }
    }

    private void run() throws Exception {
        String crashed = start(End.CRASH);
        check(!crashed.contains(UNFINISHED), "nothing to report before the first start");
        expect(crashed, "Swiftboot 1.2.3", "A step", "Could not test: java.nio.file.AccessDeniedException: Access is denied", "StartLogTest.writeProblems",
            "java.lang.UnsatisfiedLinkError: A dynamic link library", "caused by java.lang.NoSuchMethodError", "[unnamed]", "[ForkJoinPool.commonPool-worker-1]", "Overlay [user].dll");

        String good = start(End.IN_THE_MENU);
        expect(good, "Main menu shows on Some Card", "Start finished", UNFINISHED, "EXCEPTION_ACCESS_VIOLATION (0xc0000005)", "C  [zip.dll+0x4b3c]",
            "Thread: main", "java.util.zip.Inflater.inflateBytesBytes", "elapsed time: 5.0066 seconds", "Loaded DLLs: RTSSHooks64.dll, zip.dll",
            "reading address 0x0000000000000008");

        String closed = start(End.CLOSED_WHILE_LOADING);
        expect(closed.split(UNFINISHED)[1], "EXCEPTION_ACCESS_VIOLATION");

        String last = start(End.IN_THE_MENU).split(UNFINISHED)[1];
        expect(last, "Java is closing");
        check(!last.contains("EXCEPTION_ACCESS_VIOLATION"), "only the last unfinished start is kept");
        System.out.println("OK: the log has what a bug report needs and nothing private");
    }

    // returns the report the player could copy
    private String start(End end) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp", System.getProperty("java.class.path"),
            StartLogTest.class.getName(), game.toString(), end.name()).redirectErrorStream(true).redirectOutput(game.resolve("output.txt").toFile()).start();
        process.waitFor();
        Path report = game.resolve("report.txt");
        check(Files.exists(report), "the start failed:\n" + Files.readString(game.resolve("output.txt"), StandardCharsets.ISO_8859_1));
        String text = Files.readString(report);
        Files.delete(report);
        return text;
    }

    @SuppressWarnings("unchecked")
    private void play(End end) throws Exception {
        StartLog log = StartLog.begin(game, "Swiftboot 1.2.3");
        log.stepWhenMenuShows();
        writeProblems();
        log.step("A step");
        if (end == End.IN_THE_MENU) {
            ((Consumer<String>) System.getProperties().get(Hooks.GRAPHICS)).accept("Some Card, OpenGL 4.6");
            log.finish();
        }
        Files.writeString(game.resolve("report.txt"), ((Supplier<String>) System.getProperties().get(Hooks.REPORT)).get());
        if (end == End.CRASH) {
            writeCrashReport();
            Runtime.getRuntime().halt(1);
        }
    }

    private void writeProblems() throws InterruptedException {
        Log.problem("Could not test", new AccessDeniedException(HOME + "\\Private\\a.jar", null, "Access is denied"));
        Log.problem("Could not test", new IllegalStateException("PlayerOne on secret-server.net --accessToken " + TOKEN,
            new NoSuchMethodError("void a.B.c() in " + HOME + "\\Private folder\\b.jar")));
        Log.problem("Could not test", new UnsatisfiedLinkError(HOME + "\\Private\\x.dll: A dynamic link library (DLL) initialization routine failed"));
        Log.problem("Could not test", new ExceptionInInitializerError("Exception java.lang.IllegalStateException: PlayerOne on secret-server.net"));
        Log.write("Read /home/" + USER + "/Private/file");
        Log.write("Overlay " + USER + ".dll");
        for (String name : List.of("Connection to secret-server.net", "ForkJoinPool.commonPool-worker-1")) {
            Thread thread = new Thread(() -> Log.write("On a thread"), name);
            thread.start();
            thread.join();
        }
    }

    // the parts of a real report that matter here
    private void writeCrashReport() throws IOException {
        Files.writeString(game.resolve("hs_err_pid" + ProcessHandle.current().pid() + ".log"), """
            #
            # A fatal error has been detected by the Java Runtime Environment:
            #
            #  EXCEPTION_ACCESS_VIOLATION (0xc0000005) at pc=0x00007ffb4d004b3c, pid=1234, tid=5678
            #
            # JRE version: OpenJDK Runtime Environment Microsoft-1 (21.0.13+1) (build 21.0.13+1-LTS)
            # Problematic frame:
            # C  [zip.dll+0x4b3c]
            # Core dump will be written. Default location: %1$s\\Private\\hs_err.mdmp

            Command Line: -Xmx8G -Dkey=%2$s cpw.Main --username PlayerOne --accessToken %2$s --server secret-server.net
            Time: Mon Dec 28 2026 elapsed time: 5.0066 seconds (0d 0h 0m 5s)

            Current thread (0x000001):  JavaThread "main"             [_thread_in_native, id=5678, stack(0x01,0x02) (1024K)]

            Native frames: (J=compiled Java code, j=interpreted, Vv=VM code, C=native code)
            C  [zip.dll+0x4b3c]

            Java frames: (J=compiled Java code, j=interpreted, Vv=VM code)
            j  java.util.zip.Inflater.inflateBytesBytes(J[BII[BII)J+0 java.base@21.0.13

            siginfo: EXCEPTION_ACCESS_VIOLATION (0xc0000005), reading address 0x0000000000000008

            Registers:
            RAX=0xdeadbeef

            Dynamic libraries:
            0x00007ffb4d000000 - 0x00007ffb4d010000 \t%1$s\\Private\\bin\\zip.dll
            0x00007ffb5d000000 - 0x00007ffb5d010000 \tC:\\Program Files (x86)\\Overlay\\RTSSHooks64.dll

            VM Arguments:
            java_command: cpw.Main --accessToken %2$s

            Environment Variables:
            MY_PASSWORD=%2$s
            USERNAME=%3$s
            """.formatted(HOME, TOKEN, USER));
    }

    private static void expect(String report, String... parts) {
        for (String part : parts) {
            check(report.contains(part), "missing in the report: " + part + "\n" + report);
        }
        for (String secret : SECRETS) {
            check(!report.contains(secret), "private detail in the report: " + secret + "\n" + report);
        }
    }
}
