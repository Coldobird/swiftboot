package dev.swiftboot.game.startup;

import com.mojang.blaze3d.audio.Library;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicReference;

/** Loads OpenAL and queries the default sound device while mods are loading. The sound engine needs it much later. */
public final class SoundDevicePrefetch {
    private static final AtomicReference<FutureTask<String>> PENDING = new AtomicReference<>();

    private SoundDevicePrefetch() {
    }

    public static void start() {
        FutureTask<String> task = new FutureTask<>(Library::getDefaultDeviceName);
        PENDING.set(task);
        Thread thread = new Thread(task, "Swiftboot sound devices");
        thread.setDaemon(true);
        thread.start();
    }

    /** Returns the prefetched name once. The sound engine notices by itself if the default device changes later. */
    public static String defaultDeviceName() {
        FutureTask<String> task = PENDING.getAndSet(null);
        if (task != null) {
            try {
                return task.get();
            } catch (Exception e) {
                // try again below so the caller gets the original error
            }
        }
        return Library.getDefaultDeviceName();
    }
}
