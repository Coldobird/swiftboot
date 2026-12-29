package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.check;

import java.util.concurrent.CompletableFuture;

public final class WorkersTest {
    private final Workers workers = new Workers();

    public static void main(String[] args) {
        new WorkersTest().tasksUseCallersClassLoader();
        System.out.println("OK: background tasks see the same classes as the thread that starts them");
    }

    // the game's class loader is only set after the threads exist
    private void tasksUseCallersClassLoader() {
        for (int i = 0; i < 20; i++) {
            ClassLoader loader = new ClassLoader(WorkersTest.class.getClassLoader()) { };
            Thread.currentThread().setContextClassLoader(loader);
            ClassLoader seen = CompletableFuture.supplyAsync(() -> Thread.currentThread().getContextClassLoader(), workers).join();
            check(seen == loader, "task " + i + " used " + seen);
        }
    }
}
