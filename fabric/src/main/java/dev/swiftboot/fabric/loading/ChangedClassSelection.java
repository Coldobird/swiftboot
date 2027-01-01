package dev.swiftboot.fabric.loading;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Finds the changed classes that work in another start. Mixin gives some methods and classes a name that is different at
 * each start, so everything that uses such a name has to be kept together, or not at all.
 */
final class ChangedClassSelection {
    private static final String VARIABLES = ".sugar.impl.ref.generated.";
    private static final String VARIABLES_CREATOR = ".sugar.impl.ref.LocalRefClassGenerator";
    private static final String UNIQUE = "Lorg/spongepowered/asm/mixin/Unique;";
    private static final String ACCESSOR = "Lorg/spongepowered/asm/mixin/gen/Accessor;";
    private static final String INVOKER = "Lorg/spongepowered/asm/mixin/gen/Invoker;";
    private static final int CLASS_CONSTANT = 7;
    // TransformRules asks Mixin who changed them, and Mixin doesn't know that of kept classes
    private static final String SHADER_PATCHING = "net.irisshaders.iris.pipeline.transform.";

    private final MixinTargets targets;
    private final Map<String, byte[]> changed;
    private final Map<String, byte[]> generated;
    // null for a class that doesn't exist
    private final Function<String, byte[]> transform;
    private final Function<String, byte[]> generate;
    private final Set<String> variableClasses = new TreeSet<>();
    private final Map<String, byte[]> neededGenerated = new LinkedHashMap<>();

    ChangedClassSelection(MixinTargets targets, Map<String, byte[]> changed, Map<String, byte[]> generated,
        Function<String, byte[]> transform, Function<String, byte[]> generate) {
        this.targets = targets;
        this.changed = new LinkedHashMap<>(changed);
        this.generated = generated;
        this.transform = transform;
        this.generate = generate;
    }

    ChangedClasses select() {
        Set<String> dropped = new HashSet<>(targets.changedByModCode());
        List<Set<String>> together = new ArrayList<>();
        Set<IMixinInfo> all = targets.all();
        Map<String, IMixinInfo> byName = all.stream().collect(Collectors.toMap(mixin -> mixin.getClassName().replace('.', '/'), mixin -> mixin, (a, b) -> a));
        for (IMixinInfo mixin : all) {
            Set<String> classes = MixinTargets.targetsOf(mixin);
            ClassNode node = mixin.getClassNode(0);
            if (isStaticAccessor(node)) {
                if (changed.keySet().containsAll(classes)) {
                    changed.computeIfAbsent(mixin.getClassName(), transform);
                }
                together.add(Stream.concat(classes.stream(), Stream.of(mixin.getClassName())).collect(Collectors.toSet()));
            }
            IMixinInfo parent = byName.get(node.superName);
            if (parent != null && hasRenamedMethods(parent.getClassNode(0))) {
                together.add(Stream.concat(classes.stream(), MixinTargets.targetsOf(parent).stream()).collect(Collectors.toSet()));
            }
        }
        changed.forEach((name, type) -> {
            if (name.startsWith(SHADER_PATCHING) || !canBeKept(type)) {
                dropped.add(name);
            }
        });
        dropGroups(together, dropped);
        changed.keySet().removeAll(dropped);
        return new ChangedClasses(targets.signature(), changed, neededGenerated, variableClasses);
    }

    private void dropGroups(List<Set<String>> together, Set<String> dropped) {
        List<Set<String>> left = new ArrayList<>(together);
        while (true) {
            List<Set<String>> broken = left.stream()
                .filter(group -> group.stream().anyMatch(name -> dropped.contains(name) || !changed.containsKey(name))).toList();
            if (broken.isEmpty()) {
                return;
            }
            broken.forEach(dropped::addAll);
            left.removeAll(broken);
        }
    }

    // its methods call ones in the target that Mixin has renamed
    private static boolean isStaticAccessor(ClassNode mixin) {
        return (mixin.access & Opcodes.ACC_INTERFACE) != 0
            && mixin.methods.stream().anyMatch(method -> (method.access & Opcodes.ACC_STATIC) != 0
                && (has(method.visibleAnnotations, ACCESSOR) || has(method.visibleAnnotations, INVOKER)));
    }

    private static boolean hasRenamedMethods(ClassNode mixin) {
        return mixin.methods.stream().anyMatch(method -> (method.access & Opcodes.ACC_PRIVATE) == 0
            && (has(method.visibleAnnotations, UNIQUE) || has(method.invisibleAnnotations, UNIQUE)));
    }

    private static boolean has(List<AnnotationNode> annotations, String type) {
        return annotations != null && annotations.stream().anyMatch(annotation -> annotation.desc.equals(type));
    }

    private boolean canBeKept(byte[] type) {
        Map<String, byte[]> needed = new LinkedHashMap<>();
        Set<String> creators = new HashSet<>();
        Deque<byte[]> open = new ArrayDeque<>(List.of(type));
        while (!open.isEmpty()) {
            for (String used : classesIn(open.pop())) {
                int variable = used.indexOf(VARIABLES);
                if (used.startsWith(MixinTargets.NUMBERED)) {
                    return false;
                } else if (variable >= 0) {
                    creators.add(used.substring(0, variable) + VARIABLES_CREATOR);
                } else if (MixinTargets.INNER_CLASS_OF_MIXIN.matcher(used).matches()) {
                    byte[] inner = generated.computeIfAbsent(used, generate);
                    if (inner == null) {
                        return false;
                    }
                    if (needed.put(used, inner) == null) {
                        open.push(inner);
                    }
                }
            }
        }
        neededGenerated.putAll(needed);
        variableClasses.addAll(creators);
        return true;
    }

    private static Collection<String> classesIn(byte[] type) {
        ClassReader reader = new ClassReader(type);
        char[] buffer = new char[reader.getMaxStringLength()];
        Set<String> names = new HashSet<>();
        for (int i = 1; i < reader.getItemCount(); i++) {
            int item = reader.getItem(i);
            // the second half of a long or double has no item
            if (item > 0 && reader.readByte(item - 1) == CLASS_CONSTANT) {
                names.add(MixinTargets.dotted(reader.readUTF8(item, buffer)));
            }
        }
        return names;
    }
}
