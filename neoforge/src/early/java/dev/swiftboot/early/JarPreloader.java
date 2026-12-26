package dev.swiftboot.early;

import cpw.mods.jarhandling.JarContents;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;

/**
 * Opens the jars FML is about to read on several threads. On Windows the JDK spends about 8 ms per jar, mostly
 * checking if the volume is writable, and FML opens them one by one.
 */
final class JarPreloader {
    private record OpenJar(List<FileState> states, JarContents contents) {
    }

    private final Map<List<Path>, FutureTask<OpenJar>> tasks = new ConcurrentHashMap<>();
    private final ModDescriptions descriptions;
    private final Consumer<JarContents> packages;

    JarPreloader(ModDescriptions descriptions, Consumer<JarContents> packages) {
        this.descriptions = descriptions;
        this.packages = packages;
    }

    /** @param mods each element is the list of files of one mod */
    void preload(Collection<List<Path>> mods, Executor workers) {
        for (List<Path> files : mods) {
            FutureTask<OpenJar> task = new FutureTask<>(() -> open(files));
            if (tasks.putIfAbsent(files, task) == null) {
                workers.execute(task);
            }
        }
    }

    /** Replaces JarContents.of(Collection). */
    JarContents take(Collection<Path> files) {
        FutureTask<OpenJar> task = tasks.remove(List.copyOf(files));
        if (task != null) {
            task.run();
            try {
                OpenJar jar = task.get();
                if (jar.states.equals(FileState.of(files))) {
                    return jar.contents;
                }
                jar.contents.close();
            } catch (ExecutionException | IOException e) {
                // opening them again gives the same result, or the error FML expects
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return JarContents.of(files);
    }

    void finish() {
        for (List<Path> files : List.copyOf(tasks.keySet())) {
            FutureTask<OpenJar> task = tasks.remove(files);
            if (task != null && !task.cancel(false)) {
                try {
                    task.get().contents.close();
                } catch (Exception e) {
                    // never opened
                }
            }
        }
    }

    private OpenJar open(List<Path> files) throws IOException {
        List<FileState> states = FileState.of(files);
        JarContents contents = JarContents.of(files);
        // FML needs both later, JarContents caches them
        packages.accept(contents);
        contents.getPackages();
        contents.getMetaInfServices();
        try {
            descriptions.read(files, contents);
        } catch (RuntimeException e) {
            // FML will report it when it reads them
        }
        return new OpenJar(states, contents);
    }
}
