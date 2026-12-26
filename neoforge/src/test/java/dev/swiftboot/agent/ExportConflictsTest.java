package dev.swiftboot.agent;

import java.io.PrintStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.module.Configuration;
import java.lang.module.FindException;
import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReader;
import java.lang.module.ModuleReference;
import java.lang.module.ResolutionException;
import java.lang.module.ResolvedModule;
import java.lang.reflect.Field;
import java.util.*;

/** Checks that the JDK accepts and rejects the same module graphs when it only sees what ExportConflicts leaves over. */
public final class ExportConflictsTest {
    private final Random random = new Random(11);
    private final JdkCheck jdk = new JdkCheck();

    public static void main(String[] args) throws Throwable {
        new ExportConflictsTest().run();
    }

    private void run() throws Throwable {
        int rejected = 0;
        int shortened = 0;
        for (int round = 0; round < 3000; round++) {
            Map<ResolvedModule, Set<ResolvedModule>> graph = graph(2 + random.nextInt(12), random.nextInt(4) == 0 ? 0.3 : 0.005);
            Map<ResolvedModule, Set<ResolvedModule>> rest = ExportConflicts.unchecked(graph);
            boolean expected = jdk.accepts(graph);
            if (expected != jdk.accepts(rest)) {
                throw new AssertionError("round " + round + ": the JDK " + (expected ? "accepts " : "rejects ") + graph);
            }
            rejected += expected ? 0 : 1;
            shortened += rest.size() < graph.size() ? 1 : 0;
        }
        if (rejected < 100 || shortened < 100) {
            throw new AssertionError("graphs too similar: " + rejected + " rejected, " + shortened + " shortened");
        }
        System.out.println("OK: 3000 module graphs give the same result as in the JDK, " + rejected + " rejected, " + shortened + " shortened");
    }

    private Map<ResolvedModule, Set<ResolvedModule>> graph(int size, double collision) throws Throwable {
        List<ResolvedModule> modules = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            String name = random.nextDouble() < collision / 4 ? "m0" : "m" + i;
            modules.add(jdk.resolved(random.nextInt(4) == 0 ? explicit(name, i, size, collision) : automatic(name, i, collision)));
        }
        Map<ResolvedModule, Set<ResolvedModule>> graph = new HashMap<>();
        for (ResolvedModule module : modules) {
            Set<ResolvedModule> reads = new HashSet<>();
            boolean automatic = module.reference().descriptor().isAutomatic();
            for (ResolvedModule other : modules) {
                if (other != module && (automatic || random.nextBoolean())) {
                    reads.add(other);
                }
            }
            graph.put(module, reads);
        }
        return graph;
    }

    private ModuleDescriptor automatic(String name, int index, double collision) {
        return ModuleDescriptor.newAutomaticModule(name).packages(packages(index, collision)).build();
    }

    private ModuleDescriptor explicit(String name, int index, int size, double collision) {
        ModuleDescriptor.Builder builder = ModuleDescriptor.newModule(name);
        Set<String> packages = packages(index, collision);
        builder.packages(packages);
        for (String source : packages) {
            switch (random.nextInt(3)) {
                case 0 -> builder.exports(source);
                case 1 -> builder.exports(source, Set.of("m" + random.nextInt(size)));
                default -> { }
            }
        }
        if (random.nextInt(3) == 0) {
            builder.uses("p" + random.nextInt(size) + ".a.Service");
        }
        return builder.build();
    }

    private Set<String> packages(int index, double collision) {
        Set<String> packages = new HashSet<>(Set.of("p" + index + ".a", "p" + index + ".b"));
        if (random.nextDouble() < collision) {
            packages.add("p" + random.nextInt(index + 1) + ".a");
        }
        return packages;
    }

    // the Resolver method that ExportConflicts shortens
    private static final class JdkCheck {
        private final MethodHandle check;
        private final MethodHandle resolved;

        JdkCheck() {
            try {
                MethodHandles.Lookup lookup = trustedLookup();
                Class<?> resolver = Class.forName("java.lang.module.Resolver");
                MethodType arguments = MethodType.methodType(void.class, ModuleFinder.class, List.class, ModuleFinder.class, PrintStream.class);
                Object instance = lookup.findConstructor(resolver, arguments).invoke(ModuleFinder.of(), List.of(), ModuleFinder.of(), (PrintStream) null);
                check = lookup.findVirtual(resolver, "checkExportSuppliers", MethodType.methodType(void.class, Map.class)).bindTo(instance);
                resolved = lookup.findConstructor(ResolvedModule.class, MethodType.methodType(void.class, Configuration.class, ModuleReference.class));
            } catch (Throwable error) {
                throw new IllegalStateException(error);
            }
        }

        boolean accepts(Map<ResolvedModule, Set<ResolvedModule>> graph) throws Throwable {
            try {
                check.invoke(graph);
                return true;
            } catch (ResolutionException | FindException e) {
                return false;
            }
        }

        ResolvedModule resolved(ModuleDescriptor descriptor) throws Throwable {
            return (ResolvedModule) resolved.invoke(Configuration.empty(), (ModuleReference) new ModuleReference(descriptor, null) {
                @Override
                public ModuleReader open() {
                    throw new UnsupportedOperationException();
                }
            });
        }

        @SuppressWarnings("removal")
        private static MethodHandles.Lookup trustedLookup() throws ReflectiveOperationException {
            Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
            Field lookup = MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
            return (MethodHandles.Lookup) unsafe.getObject(unsafe.staticFieldBase(lookup), unsafe.staticFieldOffset(lookup));
        }
    }
}
