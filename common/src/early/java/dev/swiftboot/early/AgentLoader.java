package dev.swiftboot.early;

import dev.swiftboot.agent.Log;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Path;

/**
 * Loads this jar as a Java agent into the running game, using the JDK's own entry point for "Launcher-Agent-Class".
 * No extra process or launcher argument needed.
 */
final class AgentLoader {
    private AgentLoader() {
    }

    static void load() {
        try {
            Path jar = OwnJar.path();
            MethodHandles.Lookup lookup = TrustedLookup.get();
            // the JDK looks up the agent class in the system class loader
            ClassLoader system = ClassLoader.getSystemClassLoader();
            lookup.findVirtual(system.getClass(), "appendToClassPathForInstrumentation", MethodType.methodType(void.class, String.class))
                .invoke(system, jar.toString());
            Class<?> instrumentation = Class.forName("sun.instrument.InstrumentationImpl", false, null);
            lookup.findStatic(instrumentation, "loadAgent", MethodType.methodType(void.class, String.class))
                .invoke(pathForNativeCode(jar));
        } catch (Throwable error) {
            // not fatal, the game just starts at normal speed
            Log.problem("Could not install early patches", error);
        }
    }

    // The JDK's native code can't open paths with accents on Windows, e.g. any user folder of a "João". The game runs
    // in its own folder, so a relative path avoids it.
    private static String pathForNativeCode(Path jar) {
        Path here = Path.of("").toAbsolutePath();
        if (isAscii(jar) || !here.getRoot().equals(jar.getRoot())) {
            return jar.toString();
        }
        Path relative = here.relativize(jar);
        return (isAscii(relative) ? relative : jar).toString();
    }

    private static boolean isAscii(Path path) {
        return path.toString().chars().allMatch(character -> character < 128);
    }
}
