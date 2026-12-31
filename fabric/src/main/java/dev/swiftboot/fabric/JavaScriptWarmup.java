package dev.swiftboot.fabric;

import dev.swiftboot.agent.Log;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Cobblemon blocks on its JavaScript battle engine later. Running any script loads the same interpreter. */
public final class JavaScriptWarmup implements PreLaunchEntrypoint {
    // Older versions of Cobblemon, such as 1.7.3, contain a renamed copy of the interpreter.
    private static final String RENAMED_CONTEXT = "com.cobblemon.mod.relocations.graalvm.polyglot.Context";

    @Override
    public void onPreLaunch() {
        if (!FabricLoader.getInstance().isModLoaded("cobblemon")) {
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                runScript();
            } catch (Exception | LinkageError e) {
                Log.problem("Could not start JavaScript early", e);
            }
        }, "Swiftboot JavaScript");
        thread.setDaemon(true);
        thread.setContextClassLoader(JavaScriptWarmup.class.getClassLoader());
        thread.start();
    }

    private static void runScript() throws Exception {
        boolean renamed = JavaScriptWarmup.class.getClassLoader().getResource(RENAMED_CONTEXT.replace('.', '/') + ".class") != null;
        Class<?> type = Class.forName(renamed ? RENAMED_CONTEXT : "org.graalvm.polyglot.Context");
        Class<?> builderType = Class.forName(type.getName() + "$Builder");
        Object builder = type.getMethod("newBuilder", String[].class).invoke(null, (Object) new String[] {"js"});
        builderType.getMethod("option", String.class, String.class).invoke(builder, "engine.WarnInterpreterOnly", "false");
        try (AutoCloseable context = (AutoCloseable) builderType.getMethod("build").invoke(builder)) {
            type.getMethod("eval", String.class, CharSequence.class).invoke(context, "js", "(function(){return [1].map(String).join('')})()");
        }
    }
}
