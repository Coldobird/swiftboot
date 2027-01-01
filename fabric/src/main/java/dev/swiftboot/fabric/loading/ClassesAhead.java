package dev.swiftboot.fabric.loading;

import dev.swiftboot.agent.Log;
import dev.swiftboot.early.Background;
import dev.swiftboot.early.ModClassPath;
import dev.swiftboot.early.Workers;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/**
 * Fabric starts the mods one after another, and most of that time goes into loading their classes. This loads the
 * classes of the last start on the idle processor cores. They are not initialized.
 */
public final class ClassesAhead {
    private static FutureTask<ClassesAhead> prepared;
    private static volatile ClassesAhead current;

    private final ClassLoader loader = ClassesAhead.class.getClassLoader();
    // exists while a start uses what an earlier one kept and hasn't got to the end
    private final Path unfinished;
    private final ClassList list;
    private final KeptChanges changes;
    private volatile List<ClassList.Entry> known;
    // null if the list exists already
    private volatile Map<String, Boolean> recorded;

    private ClassesAhead(Path cache, String mods) throws IOException {
        unfinished = cache.resolve("classes-unfinished.txt");
        Path classes = cache.resolve("classes.txt");
        Path changed = cache.resolve("changed-classes.bin");
        if (Files.exists(unfinished)) {
            // maybe because of them
            Files.deleteIfExists(classes);
            Files.deleteIfExists(changed);
            Files.delete(unfinished);
        }
        list = new ClassList(classes, mods);
        changes = new KeptChanges(changed, mods);
        known = list.read();
    }

    /** Reads what the last start with these mods kept. */
    public static void prepare(Path cache, String mods) {
        prepared = new FutureTask<>(() -> new ClassesAhead(cache, mods));
        Background.start("class list", prepared);
    }

    /** Called when the game itself starts: by then everything that can transform its classes is known. */
    public static void begin() {
        // Fabric has added the game's own jars by now
        ModClassPath.update();
        try {
            ClassesAhead ahead = prepared.get();
            List<ClassList.Entry> classes = ahead.known;
            KnotLoader knot = new KnotLoader(ahead.loader);
            IMixinTransformer mixin = knot.transformer();
            MixinTargets targets = targets(mixin);
            boolean reusesChanges = ahead.changes.begin(mixin, targets);
            TransformedOnce transformer = new TransformedOnce(mixin, targets == null ? TransformedOnce.Limits.UNKNOWN : targets,
                classes.isEmpty() ? ahead::transformed : null, targets == null || reusesChanges ? null : ahead.changes);
            if (reusesChanges) {
                ahead.changes.use(transformer);
            }
            if (classes.isEmpty()) {
                ahead.recorded = Collections.synchronizedMap(new LinkedHashMap<>());
            }
            if (!classes.isEmpty() || reusesChanges) {
                Files.writeString(ahead.unfinished, "");
            }
            knot.setTransformer(transformer);
            current = ahead;
            // without knowing Mixin's locks, two threads could wait for each other
            if (!classes.isEmpty() && targets != null) {
                Background.start("classes", () -> ahead.load(classes, targets.changedByModCode(), transformer));
            }
        } catch (ExecutionException | InterruptedException | IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
            Log.problem("Could not load classes early", e);
        }
    }

    // null if another mod's transformer could change more than Mixin does
    private static MixinTargets targets(IMixinTransformer transformer) {
        if (!TransformedOnce.isMixin(transformer)) {
            return null;
        }
        try {
            return new MixinTargets(transformer);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.problem("Could not find out which mixins there are", e);
            return null;
        }
    }

    private void transformed(String name, boolean changed) {
        Map<String, Boolean> names = recorded;
        if (names != null) {
            names.put(name, changed);
        }
    }

    /** The positions of these classes and of all that extend them. */
    private static Set<Integer> withChildren(Set<String> names, List<ClassList.Entry> classes) {
        Set<Integer> found = new HashSet<>();
        int before;
        do {
            before = found.size();
            for (int i = 0; i < classes.size(); i++) {
                if (names.contains(classes.get(i).name()) || !Collections.disjoint(found, classes.get(i).parents())) {
                    found.add(i);
                }
            }
        } while (found.size() > before);
        return found;
    }

    /** @param left names of classes that the game has to load itself */
    private void load(List<ClassList.Entry> classes, Set<String> left, TransformedOnce transformer) {
        Set<Integer> skipped = withChildren(left, classes);
        AtomicInteger loadedClasses = new AtomicInteger();
        // Mixin transforms one class at a time
        Workers transforming = new Workers("swiftboot-transforming", 1);
        Workers loading = new Workers("swiftboot-loading", Math.max(1, Runtime.getRuntime().availableProcessors() - 2));
        List<CompletableFuture<Void>> loaded = Stream.generate(() -> new CompletableFuture<Void>()).limit(classes.size()).toList();
        List<CompletableFuture<Void>> finished = new ArrayList<>(classes.size());
        AtomicInteger failed = new AtomicInteger();
        AtomicInteger loadedLambdas = new AtomicInteger();
        for (int i = 0; i < classes.size(); i++) {
            if (skipped.contains(i)) {
                continue;
            }
            ClassList.Entry entry = classes.get(i);
            CompletableFuture<Void> done = loaded.get(i);
            // in the recorded order, because a mixin plugin can depend on classes from before
            Stream<CompletableFuture<Void>> needed = Stream.concat(
                Stream.of(CompletableFuture.runAsync(() -> transformer.prepare(entry.name(), entry.changed(), () -> read(entry.name())), transforming)),
                entry.parents().stream().map(loaded::get));
            finished.add(CompletableFuture.allOf(needed.toArray(CompletableFuture[]::new)).handleAsync((nothing, error) -> {
                Set<String> lambdas = Set.of();
                try {
                    if (error == null) {
                        lambdas = writeLambdas(entry, transformer);
                        Class.forName(entry.name(), false, loader);
                        loadedClasses.incrementAndGet();
                    } else {
                        failed.incrementAndGet();
                    }
                } catch (ClassNotFoundException | RuntimeException | LinkageError e) {
                    // the game gets the same error if it needs this class
                    failed.incrementAndGet();
                } finally {
                    done.complete(null);
                }
                lambdas.forEach(this::loadLambda);
                loadedLambdas.addAndGet(lambdas.size());
                return null;
            }, loading));
        }
        CompletableFuture.allOf(finished.toArray(CompletableFuture[]::new)).thenRun(() -> Log.write("Loaded " + loadedClasses
            + " classes and " + loadedLambdas + " lambdas early, failed " + failed + ", left " + skipped.size()));
    }

    private static Set<String> writeLambdas(ClassList.Entry entry, TransformedOnce transformer) {
        if (entry.lambdas().isEmpty()) {
            return Set.of();
        }
        try {
            return transformer.writeLambdas(entry.name(), entry.lambdas(), () -> read(entry.name()));
        } catch (Exception e) {
            Log.problem("Java creates the lambdas of " + entry.name(), e);
            return Set.of();
        }
    }

    private void loadLambda(String name) {
        try {
            Class.forName(name, false, loader);
        } catch (ClassNotFoundException | RuntimeException | LinkageError e) {
            Log.problem("Could not load the lambda " + name + " early", e);
        }
    }

    private static byte[] read(String name) throws IOException {
        return FabricLauncherBase.getLauncher().getClassByteArray(name, true);
    }

    private static byte[] readOrNull(String name) {
        try {
            return read(name);
        } catch (IOException e) {
            return null;
        }
    }

    /** Only those that the last start loaded. */
    public static Stream<Class<?>> directSubclasses(Class<?> parent) {
        ClassesAhead ahead = current;
        if (ahead == null) {
            return Stream.empty();
        }
        List<String> names = ahead.known.stream().map(ClassList.Entry::name).toList();
        int position = names.indexOf(parent.getName());
        return ahead.known.stream().filter(entry -> entry.parents().contains(position)).flatMap(entry -> ahead.find(entry.name()));
    }

    private Stream<Class<?>> find(String name) {
        try {
            return Stream.of(Class.forName(name, false, loader));
        } catch (ClassNotFoundException | RuntimeException | LinkageError e) {
            return Stream.empty();
        }
    }

    /** Everything is loaded, later classes depend on what the player does. */
    public static void finish() {
        ClassesAhead ahead = current;
        if (ahead == null) {
            return;
        }
        ahead.known = List.of();
        try {
            Files.deleteIfExists(ahead.unfinished);
        } catch (IOException e) {
            Log.problem("The next start can't load classes early", e);
        }
        Background.start("changed classes", () -> ahead.changes.finish(ClassesAhead::readOrNull));
        if (ahead.recorded == null) {
            return;
        }
        Map<String, Boolean> names;
        synchronized (ahead.recorded) {
            names = new LinkedHashMap<>(ahead.recorded);
        }
        ahead.recorded = null;
        Map<String, Set<String>> lambdas = LambdaRecorder.finish();
        Background.start("class list", () -> {
            try {
                ahead.list.write(names, lambdas, ahead.loader);
            } catch (IOException e) {
                Log.problem("Could not save the class list", e);
            }
        });
    }
}
