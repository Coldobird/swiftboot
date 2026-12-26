package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;

final class LaunchHooks {
    private LaunchHooks() {
    }

    /** Registers a hook. If it fails, the mod loader does the work itself. */
    static void optional(String name, ThrowingFunction<Object[], Object> hook) {
        Hooks.register(name, (Object[] call) -> {
            try {
                return hook.apply(call);
            } catch (Throwable error) {
                System.err.println("[Swiftboot] " + name + " failed: " + error);
                return null;
            }
        });
    }

    static void whenLoaded(Runnable next) {
        Object other = System.getProperties().get(BytecodeChecks.LOADED_HOOK);
        System.getProperties().put(BytecodeChecks.LOADED_HOOK, (Runnable) () -> {
            if (other != null) {
                ((Runnable) other).run();
            }
            next.run();
        });
    }
}
