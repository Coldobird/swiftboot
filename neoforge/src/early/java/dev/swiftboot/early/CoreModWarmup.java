package dev.swiftboot.early;

import java.io.Reader;
import java.io.StringReader;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import net.neoforged.coremod.CoreModScriptingEngine;
import net.neoforged.coremod.ICoreModScriptSource;

/** Starts the coremod JavaScript engine in the background by running a dummy script. */
final class CoreModWarmup {
    private static final String NOTE = "coremod scripts";
    private static final String SCRIPT = """
        function initializeCoreMod() {
            var ASMAPI = Java.type('net.neoforged.coremod.api.ASMAPI');
            var Opcodes = Java.type('org.objectweb.asm.Opcodes');
            var InsnList = Java.type('org.objectweb.asm.tree.InsnList');
            var InsnNode = Java.type('org.objectweb.asm.tree.InsnNode');
            var VarInsnNode = Java.type('org.objectweb.asm.tree.VarInsnNode');
            var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');
            var list = new InsnList();
            list.add(new VarInsnNode(Opcodes.ALOAD, 0));
            list.add(new InsnNode(Opcodes.RETURN));
            for (var i = 0; i < list.size(); i++) {
                list.get(i).getOpcode();
            }
            return {
                'swiftboot_warmup': {
                    'target': { 'type': 'CLASS', 'name': 'dev.swiftboot.Unused' },
                    'transformer': function (node) { return node; }
                }
            };
        }
        """;

    private final LastLaunch lastLaunch;
    private final FutureTask<Void> warmup = new FutureTask<>(CoreModWarmup::run, null);
    private volatile boolean started;

    CoreModWarmup(LastLaunch lastLaunch) {
        this.lastLaunch = lastLaunch;
    }

    void prepare(Executor workers) {
        if (lastLaunch.contains(NOTE)) {
            started = true;
            workers.execute(warmup);
        }
    }

    Object await(Object[] call) throws Exception {
        if (!((List<?>) call[0]).isEmpty()) {
            lastLaunch.add(NOTE);
        }
        if (started) {
            warmup.get(10, TimeUnit.SECONDS);
        }
        return null;
    }

    private static void run() {
        CoreModScriptingEngine engine = new CoreModScriptingEngine();
        engine.loadCoreMod(new ICoreModScriptSource() {
            @Override
            public String getOwnerId() {
                return "swiftboot";
            }

            @Override
            public Reader readCoreMod() {
                return new StringReader(SCRIPT);
            }

            @Override
            public Reader getAdditionalFile(String name) {
                throw new UnsupportedOperationException(name);
            }

            @Override
            public String getDebugSource() {
                return "Swiftboot's warm-up script";
            }
        });
        engine.initializeCoreMods();
    }
}
