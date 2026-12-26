package dev.swiftboot.game.menu;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.client.Minecraft;

/**
 * One step of loading can take seconds, for example all entity renderers. The game code that such steps go through
 * calls this, so the menu gets a frame now and then. Clicks and keys wait until the step is done.
 */
public final class StepFrames {
    // each frame delays loading a little
    private static final long INTERVAL = 100_000_000L;
    // while the thread has nothing else to do
    private static final long WAITING_INTERVAL = 16_000_000L;

    private static StepFrames current;

    private final MenuGame game;
    private long lastFrame = System.nanoTime();
    private boolean drawing;
    private boolean aborted;
    private Throwable failure;

    private StepFrames(MenuGame game) {
        this.game = game;
    }

    /** Runs a step that the menu waits for. An error in one of the frames is thrown at the end, it isn't the step's. */
    static void run(MenuGame game, Runnable step) {
        StepFrames frames = new StepFrames(game);
        current = frames;
        try {
            step.run();
        } finally {
            current = null;
        }
        if (frames.failure != null) {
            throw new IllegalStateException("The menu failed while resources were loading", frames.failure);
        }
    }

    public static void drawIfDue() {
        drawIfDue(INTERVAL);
    }

    private static void drawIfDue(long interval) {
        StepFrames frames = current;
        if (frames != null && !frames.drawing && System.nanoTime() - frames.lastFrame >= interval && Minecraft.getInstance().isSameThread()) {
            frames.draw();
        }
    }

    /** Draws the menu until another thread is done, or returns right away if there is no menu to draw. */
    public static void waitFor(CompletableFuture<?> work) {
        while (current != null && !work.isDone() && Minecraft.getInstance().isSameThread()) {
            drawIfDue(WAITING_INTERVAL);
            LockSupport.parkNanos(WAITING_INTERVAL / 4);
        }
    }

    /** Something in the frame needs what the step hasn't loaded yet. Does nothing outside such a frame. */
    static void abortFrame() {
        if (isDrawing()) {
            current.aborted = true;
            throwIfAborted();
        }
    }

    /** A mod could catch the error of an aborted frame and go on without the texture. */
    public static void beforeShowing() {
        if (isDrawing()) {
            throwIfAborted();
        }
    }

    private static void throwIfAborted() {
        if (current.aborted) {
            throw new IllegalStateException("The menu needs more resources");
        }
    }

    static boolean isDrawing() {
        return current != null && current.drawing;
    }

    private void draw() {
        // not after an error or when the window is closing
        if (failure != null || aborted || !EarlyMenu.isLoading() || !Minecraft.getInstance().isRunning() || Minecraft.getInstance().getOverlay() != null) {
            return;
        }
        drawing = true;
        DrawingState state = new DrawingState();
        try {
            // as a task, so that input is queued
            game.swiftboot$runTask(() -> {
                try {
                    game.swiftboot$runFrame();
                } catch (Throwable error) {
                    // an aborted frame isn't shown, the next one between the steps can finish loading first
                    if (aborted) {
                        game.swiftboot$dropFrame();
                    } else {
                        failure = error;
                    }
                }
            });
        } finally {
            state.restore();
            drawing = false;
            lastFrame = System.nanoTime();
        }
    }
}
