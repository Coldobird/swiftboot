package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;
import static dev.swiftboot.TestUtil.deleteFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Simulates launches with changing mods. */
public final class BytecodeChecksTest {
    private static final String MENU_HOOK = "swiftboot.menuShown";
    private static final String LOADED_HOOK = "swiftboot.loaded";

    private enum End { BEFORE_THE_MENU, WITH_AN_ERROR, LOADED }

    // has one method that returns an int as an object
    private static final class BrokenClass extends ClassLoader {
        private static final byte[] CODE = code();

        boolean isRefused() throws Exception {
            try {
                defineClass("Broken", CODE, 0, CODE.length).getMethod("harmless").invoke(null);
                return false;
            } catch (VerifyError e) {
                return true;
            }
        }

        private static byte[] code() {
            ClassWriter writer = new ClassWriter(0);
            writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "Broken", null, "java/lang/Object", null);
            MethodVisitor broken = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "broken", "()Ljava/lang/Object;", null, null);
            broken.visitInsn(Opcodes.ICONST_1);
            broken.visitInsn(Opcodes.ARETURN);
            broken.visitMaxs(1, 0);
            MethodVisitor harmless = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "harmless", "()V", null, null);
            harmless.visitInsn(Opcodes.RETURN);
            harmless.visitMaxs(0, 0);
            return writer.toByteArray();
        }
    }

    private final Path game;

    private BytecodeChecksTest(Path game) {
        this.game = game;
    }

    public static void main(String[] args) throws Throwable {
        Path game = Files.createTempDirectory("checks");
        try {
            new BytecodeChecksTest(game).run();
        } finally {
            deleteFolder(game);
        }
    }

    private void run() throws Throwable {
        write("mods/a.jar", "a");
        write("config/some-mixins.properties", "x=1");
        start(true, End.LOADED, "first start");
        start(false, End.LOADED, "second start");
        start(false, End.LOADED, "third start");
        write("config/some-mixins.properties", "x=1");
        start(false, End.LOADED, "same settings written again");
        write("config/other.json", "changed");
        start(false, End.LOADED, "unrelated settings changed");
        write("config/some-mixins.properties", "x=2");
        start(true, End.LOADED, "mixin settings changed");
        write("mods/b.jar", "b");
        start(true, End.LOADED, "mod added");
        write("mods/b.jar", "bb");
        start(true, End.BEFORE_THE_MENU, "mod updated, crash before the menu");
        start(true, End.LOADED, "after a crash");
        start(false, End.BEFORE_THE_MENU, "unchanged, crash before the menu");
        // a real crash would end the JVM, here we have to reset the flag
        JvmFlag.find("BytecodeVerificationRemote").orElseThrow().set(true);
        start(true, End.LOADED, "after a crash without checks");
        start(false, End.WITH_AN_ERROR, "unchanged, error instead of the menu");
        start(true, End.LOADED, "after an error");
        Files.write(game.resolve(".cache/checked.txt"), new byte[] {(byte) 0xFF, (byte) 0xFE});
        start(true, End.LOADED, "damaged note");
        start(false, End.LOADED, "after a damaged note");
        startWithLinks();

        check(new Settings(game.resolve("config/swiftboot.properties")).skipsRepeatedCodeChecks(), "on by default");
        check(new Settings(game.resolve("config/swiftboot.properties")).skipsRepeatedCodeChecks(), "on in the written file");
        write("config/swiftboot.properties", "skipRepeatedCodeChecks = False");
        check(!new Settings(game.resolve("config/swiftboot.properties")).skipsRepeatedCodeChecks(), "can be turned off");
        System.out.println("BytecodeChecksTest: done");
    }

    private void startWithLinks() throws Exception {
        Path shared = Files.createDirectories(game.resolve("shared"));
        try {
            Files.createSymbolicLink(game.resolve("mods/linked"), shared);
        } catch (IOException | UnsupportedOperationException e) {
            System.out.println("Links are not tested here: " + e);
            return;
        }
        start(false, End.LOADED, "empty folder linked");
        write("shared/c.jar", "c");
        start(true, End.LOADED, "mod added to a linked folder");
        start(false, End.LOADED, "linked folder unchanged");
        // symlink loop, can't be listed
        Files.createSymbolicLink(shared.resolve("loop"), shared);
        start(true, End.LOADED, "endless folder");
        new EarlyMenuSafety(game.resolve(".cache/unfinished.txt"), new InstalledMods(game)).begin();
        check(System.getProperties().remove(EarlyMenuSafety.HOOK) == null, "early menu with an endless folder");
    }

    private void start(boolean checked, End end, String when) throws Exception {
        check(new BrokenClass().isRefused(), "checks are on before: " + when);
        new BytecodeChecks(game.resolve(".cache/checked.txt"), new InstalledMods(game)).begin();
        check(new BrokenClass().isRefused() == checked, when);
        Runnable menu = (Runnable) System.getProperties().remove(MENU_HOOK);
        Runnable loaded = (Runnable) System.getProperties().remove(LOADED_HOOK);
        if (end != End.BEFORE_THE_MENU && menu != null) {
            menu.run();
            check(new BrokenClass().isRefused(), "checks are on in the menu: " + when);
            if (end == End.LOADED) {
                loaded.run();
            }
        }
    }

    private void write(String name, String content) throws IOException {
        Path file = game.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
}
