package dev.swiftboot.fabric.loading;

import dev.swiftboot.agent.Log;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/**
 * LibJF parses and rewrites every class just to patch a few methods on implementations of one interface. If the class
 * bytes contain neither the interface name nor any of the method names, skip it.
 */
public final class LibJfShortcut extends ForwardingTransformer {
    private static final String LIBJF = "io.gitlab.jfronny.libjf.unsafe.asm.";
    private static final String INTERFACE_PATCH = LIBJF + "patch.targeting.InterfaceImplTargetPatch";
    private static final String METHOD_PATCH = LIBJF + "patch.modification.MethodModificationPatch";
    private static boolean installed;

    private final IMixinTransformer libJf;
    private final ByteSearch patchedNames;
    private final ThreadLocal<byte[]> currentClass = new ThreadLocal<>();

    LibJfShortcut(IMixinTransformer mixin, IMixinTransformer libJf, Collection<String> names) {
        super(mixin);
        this.libJf = libJf;
        this.patchedNames = new ByteSearch(names.stream().map(name -> name.getBytes(StandardCharsets.UTF_8)).toList());
    }

    /** No-op without LibJF or if it has patches we don't recognize. */
    public static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        try {
            KnotLoader knot = new KnotLoader(LibJfShortcut.class.getClassLoader());
            IMixinTransformer libJf = knot.transformer();
            if (libJf == null || !libJf.getClass().getName().equals(LIBJF + "AsmTransformer")) {
                return;
            }
            List<String> names = namesOfPatchedCode(libJf);
            if (names == null || (boolean) PrivateFields.read(libJf, "export") || (boolean) PrivateFields.read(libJf, "debugLog")) {
                return;
            }
            Field mixinField = PrivateFields.find(libJf.getClass(), "delegate");
            LibJfShortcut shortcut = new LibJfShortcut((IMixinTransformer) mixinField.get(libJf), libJf, names);
            mixinField.set(libJf, shortcut.new MixinResultTransformer());
            knot.setTransformer(shortcut);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Log.problem("Could not patch LibJF", e);
        }
    }

    private static List<String> namesOfPatchedCode(Object libJf) throws ReflectiveOperationException {
        List<String> names = new ArrayList<>();
        for (Object config : (Collection<?>) PrivateFields.read(libJf, "asmConfigs")) {
            for (Object patch : (Collection<?>) PrivateFields.read(config, "patches")) {
                Object methods = patch.getClass().getName().equals(INTERFACE_PATCH) ? PrivateFields.read(patch, "methodPatch") : null;
                if (methods == null || !methods.getClass().getName().equals(METHOD_PATCH)) {
                    return null;
                }
                names.add((String) PrivateFields.read(patch, "targetInterface"));
                for (Object method : ((Map<?, ?>) PrivateFields.read(methods, "patches")).keySet()) {
                    names.add((String) PrivateFields.read(method, "name"));
                }
            }
        }
        return names;
    }

    @Override
    public byte[] transformClassBytes(String name, String transformedName, byte[] original) {
        byte[] mixinResult = mixin.transformClassBytes(name, transformedName, original);
        if (mixinResult == null || !patchedNames.isIn(mixinResult)) {
            return mixinResult;
        }
        currentClass.set(mixinResult);
        try {
            return libJf.transformClassBytes(name, transformedName, original);
        } finally {
            currentClass.remove();
        }
    }

    // passed to LibJF in place of Mixin, returns the class Mixin just produced
    private final class MixinResultTransformer extends ForwardingTransformer {
        MixinResultTransformer() {
            super(LibJfShortcut.this.mixin);
        }

        @Override
        public byte[] transformClassBytes(String name, String transformedName, byte[] original) {
            byte[] mixinResult = currentClass.get();
            currentClass.remove();
            return mixinResult == null ? super.transformClassBytes(name, transformedName, original) : mixinResult;
        }
    }
}
