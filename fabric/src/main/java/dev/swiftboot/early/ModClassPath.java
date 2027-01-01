package dev.swiftboot.early;

import dev.swiftboot.agent.Log;
import java.lang.invoke.MethodType;
import java.net.URLClassLoader;

/** Makes Fabric's class loader find classes and files without searching every mod. */
public final class ModClassPath {
    private static final int THREADS = 4;
    private static IndexedClassPath current;

    private ModClassPath() {
    }

    /** @param loader the one Fabric adds all jars to */
    public static void begin(URLClassLoader loader) {
        try {
            export();
            current = IndexedClassPath.install(loader);
            update();
        } catch (Throwable e) {
            Log.problem("Java searches the class path itself", e);
        }
    }

    /** IndexedClassPath extends a class of Java that isn't meant for others. */
    static void export() throws Throwable {
        TrustedLookup.get().findVirtual(Module.class, "implAddExportsToAllUnnamed", MethodType.methodType(void.class, String.class))
            .invoke(Object.class.getModule(), "jdk.internal.loader");
    }

    /** For the jars that were added since. */
    public static void update() {
        IndexedClassPath path = current;
        if (path != null) {
            Background.start("class path", () -> {
                long start = System.nanoTime();
                try {
                    path.update(THREADS);
                    Log.write("Class path indexed in " + (System.nanoTime() - start) / 1_000_000 + " ms");
                } catch (Exception e) {
                    Log.problem("Java searches the class path itself", e);
                }
            });
        }
    }
}
