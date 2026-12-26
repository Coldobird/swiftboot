package dev.swiftboot.agent;

import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleReference;
import java.lang.module.ResolvedModule;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

// java.lang.module.Resolver checks every module for duplicate names or packages among the modules it reads. In a
// modpack almost everything reads everything, so it repeats the same work hundreds of times. If there are no
// duplicates in the whole graph, no single module can have one either.
final class ExportConflicts {
    private ExportConflicts() {
    }

    /** Part of the graph the JDK still has to check. Everything, unless conflicts are impossible. */
    static Map<ResolvedModule, Set<ResolvedModule>> unchecked(Map<ResolvedModule, Set<ResolvedModule>> graph) {
        if (mayConflict(graph)) {
            return graph;
        }
        // only these have uses/provides to check
        Map<ResolvedModule, Set<ResolvedModule>> explicit = new HashMap<>();
        graph.forEach((module, reads) -> {
            if (!descriptor(module).isAutomatic()) {
                explicit.put(module, reads);
            }
        });
        return explicit;
    }

    private static boolean mayConflict(Map<ResolvedModule, Set<ResolvedModule>> graph) {
        Set<ResolvedModule> modules = new HashSet<>(graph.keySet());
        graph.values().forEach(modules::addAll);
        Set<String> names = new HashSet<>();
        Map<String, ModuleDescriptor> suppliers = new HashMap<>();
        for (ResolvedModule module : modules) {
            ModuleDescriptor descriptor = descriptor(module);
            if (!names.add(descriptor.name())) {
                return true;
            }
            if (descriptor.isAutomatic()) {
                for (String name : descriptor.packages()) {
                    if (suppliers.putIfAbsent(name, descriptor) != null) {
                        return true;
                    }
                }
            } else {
                for (ModuleDescriptor.Exports exports : descriptor.exports()) {
                    if (suppliers.putIfAbsent(exports.source(), descriptor) != null) {
                        return true;
                    }
                }
            }
        }
        for (ResolvedModule module : graph.keySet()) {
            ModuleDescriptor descriptor = descriptor(module);
            for (String name : descriptor.packages()) {
                ModuleDescriptor supplier = suppliers.get(name);
                if (supplier != null && supplier != descriptor) {
                    return true;
                }
            }
        }
        return false;
    }

    private static ModuleDescriptor descriptor(ResolvedModule module) {
        ModuleReference reference = module.reference();
        return reference.descriptor();
    }
}
