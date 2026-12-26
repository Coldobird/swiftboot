package dev.swiftboot.agent;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;

/** Collects the classes that access transformers change. Neighboring entries are mostly for the same class. */
final class AccessTargets implements BiFunction<Set<Object>, List<?>, Set<Object>> {
    @Override
    public Set<Object> apply(Set<Object> known, List<?> changes) {
        // NeoForge's initial set is immutable
        Set<Object> classes = known.isEmpty() ? new HashSet<>() : known;
        try {
            Method target = null;
            Method type = null;
            Object last = null;
            for (Object change : changes) {
                if (target == null) {
                    target = change.getClass().getMethod("getTarget");
                    type = target.getReturnType().getMethod("getASMType");
                }
                Object next = type.invoke(target.invoke(change));
                if (!next.equals(last)) {
                    classes.add(next);
                    last = next;
                }
            }
            return classes;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
}
