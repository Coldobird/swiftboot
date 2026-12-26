package dev.swiftboot.game.startup;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Loads Decocraft's block list and models during mod construction, so registration doesn't have to wait for them. */
public final class DecocraftModels {
    private static final DeferredStep STEP = new DeferredStep("Decocraft models");
    private static volatile List<?> entries;

    private DecocraftModels() {
    }

    public static void start(Supplier<List<?>> readEntries, Consumer<List<?>> readModels) {
        STEP.runInBackground(() -> {
            List<?> found = readEntries.get();
            readModels.accept(found);
            entries = found;
        });
    }

    public static List<?> entries() {
        if (STEP.isWorker()) {
            return null;
        }
        try {
            STEP.await();
        } catch (IllegalStateException e) {
            return null;
        }
        return entries;
    }

    public static boolean areModelsLoaded(List<?> requested) {
        return !STEP.isWorker() && requested == entries;
    }
}
