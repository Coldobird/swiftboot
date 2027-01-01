package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;
import dev.swiftboot.agent.Log;

public final class LaunchHooks {
    private LaunchHooks() {
    }

    /** Registers a hook. If it fails, the mod loader does the work itself. */
    static void optional(String name, ThrowingFunction<Object[], Object> hook) {
        Hooks.register(name, (Object[] call) -> {
            try {
                return hook.apply(call);
            } catch (Throwable error) {
                Log.problem(name + " failed", error);
                return null;
            }
        });
    }

    public static void whenLoaded(Runnable next) {
        when(Hooks.LOADED, next);
    }

    /** Only the first call counts. */
    public static void gameStarts() {
        if (System.getProperties().remove(Hooks.GAME_STARTS) instanceof Runnable waiting) {
            waiting.run();
        }
    }

    static void when(String hook, Runnable next) {
        Object other = System.getProperties().get(hook);
        Hooks.put(hook, (Runnable) () -> {
            if (other != null) {
                ((Runnable) other).run();
            }
            next.run();
        });
    }
}
