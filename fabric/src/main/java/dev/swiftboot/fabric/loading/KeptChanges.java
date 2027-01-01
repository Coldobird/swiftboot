package dev.swiftboot.fabric.loading;

import dev.swiftboot.agent.Log;
import dev.swiftboot.early.Checksum;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;
import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/** Uses the classes that Mixin changed at an earlier start, or keeps this start's for the next one. */
final class KeptChanges implements TransformedOnce.Changes {
    private static final List<Type> VARIABLE_TYPES = Stream.of("Ljava/lang/Object;", "Z", "B", "C", "S", "I", "J", "F", "D").map(Type::getType).toList();

    private final Path file;
    private final String mods;
    private ChangedClasses kept;
    private final Map<String, byte[]> changed = new LinkedHashMap<>();
    private final Map<String, byte[]> generated = new LinkedHashMap<>();
    private IMixinTransformer mixin;
    private MixinTargets targets;
    private boolean reuses;
    private boolean finished;

    KeptChanges(Path file, String mods) {
        this.file = file;
        this.mods = Checksum.of(List.of(mods));
        kept = ChangedClasses.read(file, this.mods);
    }

    /**
     * Whether the changes of the earlier start fit to this one.
     *
     * @param targets null if Mixin works differently than expected
     */
    boolean begin(IMixinTransformer transformer, MixinTargets targets) {
        mixin = transformer;
        this.targets = targets;
        if (targets == null || kept.classes().isEmpty() || !kept.signature().equals(targets.signature()) || MixinTargets.anyChanged(kept.classes().keySet())) {
            kept = ChangedClasses.NONE;
            return false;
        }
        try {
            createVariableClasses();
            reuses = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.problem("Could not use the changed classes of the last start", e);
        }
        return reuses;
    }

    // MixinExtras defines them when it first needs them, and remembers which ones it has
    private void createVariableClasses() throws ReflectiveOperationException {
        for (String creator : kept.variableClasses()) {
            var create = Class.forName(creator, true, KeptChanges.class.getClassLoader()).getMethod("getForType", Type.class);
            synchronized (mixin) {
                synchronized (targets.lock()) {
                    for (Type type : VARIABLE_TYPES) {
                        create.invoke(null, type);
                    }
                }
            }
        }
    }

    void use(TransformedOnce transformer) {
        transformer.useGenerated(kept.generated());
        kept.classes().forEach(transformer::use);
        Log.write("Using " + kept.classes().size() + " changed classes from the last start");
        kept = ChangedClasses.NONE;
    }

    @Override
    public synchronized void changed(String name, byte[] type) {
        if (!finished) {
            changed.put(name, type);
        }
    }

    @Override
    public synchronized void generated(String name, byte[] type) {
        if (!finished) {
            generated.put(name, type);
        }
    }

    /** @param read gets the content of a class file before Mixin changes it, or null */
    void finish(Function<String, byte[]> read) {
        try {
            synchronized (this) {
                finished = true;
            }
            if (reuses || changed.isEmpty()) {
                return;
            }
            ChangedClasses usable = new ChangedClassSelection(targets, changed, generated,
                name -> transform(name, read.apply(name)), name -> transform(name, null)).select();
            usable.write(file, mods);
            Log.write("Kept " + usable.classes().size() + " of " + changed.size() + " changed classes for the next start");
        } catch (IOException | RuntimeException | LinkageError e) {
            Log.problem("Could not keep the changed classes", e);
        } finally {
            changed.clear();
            generated.clear();
        }
    }

    // null if Mixin can't
    private byte[] transform(String name, byte[] original) {
        try {
            return RedirectedCalls.in(mixin.transformClassBytes(name, name, original));
        } catch (RuntimeException | Error e) {
            Log.problem("Could not prepare " + name + " for the next start", e);
            return null;
        }
    }
}
