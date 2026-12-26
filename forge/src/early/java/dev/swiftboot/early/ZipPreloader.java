package dev.swiftboot.early;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;

/**
 * Opens the jars Forge is about to read on several threads. On Windows the JDK spends about 8 ms per jar, mostly
 * checking if the volume is writable, and Forge opens them one by one.
 */
final class ZipPreloader {
    private record OpenZip(FileState state, FileSystem zip) {
    }

    private final Map<Path, FutureTask<OpenZip>> tasks = new ConcurrentHashMap<>();

    void preload(Collection<Path> files, Executor workers) {
        for (Path file : files) {
            FutureTask<OpenZip> task = new FutureTask<>(() -> new OpenZip(FileState.of(file), FileSystems.newFileSystem(file)));
            if (tasks.putIfAbsent(file, task) == null) {
                workers.execute(task);
            }
        }
    }

    /** Replaces FileSystems.newFileSystem(Path) in SecureJarHandler. Each zip is only returned once. */
    FileSystem open(Path file) throws IOException {
        FutureTask<OpenZip> task = tasks.remove(file);
        if (task != null) {
            task.run();
            try {
                OpenZip opened = task.get();
                if (opened.state.equals(FileState.of(file))) {
                    return opened.zip;
                }
                opened.zip.close();
            } catch (ExecutionException | IOException e) {
                // opening it again gives the same result, or the error Forge expects
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return FileSystems.newFileSystem(file);
    }

    void finish() {
        for (Path file : List.copyOf(tasks.keySet())) {
            FutureTask<OpenZip> task = tasks.remove(file);
            if (task != null && !task.cancel(false)) {
                try {
                    task.get().zip.close();
                } catch (Exception e) {
                    // never opened
                }
            }
        }
    }
}
