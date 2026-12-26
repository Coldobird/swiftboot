package dev.swiftboot.game.startup;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/** Runs a slow startup step on its own thread. Anything reading the result waits for it. */
public final class DeferredStep {
    private final String name;
    private volatile FutureTask<Void> work;
    private volatile Thread worker;

    public DeferredStep(String name) {
        this.name = name;
    }

    /**
     * True if the step is now running in the background. Later calls, and the worker itself, get false and run it
     * normally.
     */
    public boolean runInBackground(Runnable step) {
        synchronized (this) {
            if (work == null) {
                work = new FutureTask<>(step, null);
                worker = new Thread(work, "Swiftboot " + name);
                worker.setDaemon(true);
                worker.start();
                return true;
            }
        }
        await();
        return false;
    }

    public void await() {
        if (work == null || Thread.currentThread() == worker) {
            return;
        }
        boolean interrupted = false;
        while (true) {
            try {
                work.get();
                break;
            } catch (InterruptedException e) {
                interrupted = true;
            } catch (ExecutionException e) {
                throw new IllegalStateException(name + " failed", e.getCause());
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    public boolean isWorker() {
        return Thread.currentThread() == worker;
    }
}
