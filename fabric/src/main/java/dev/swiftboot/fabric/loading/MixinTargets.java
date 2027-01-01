package dev.swiftboot.fabric.loading;

import dev.swiftboot.early.Checksum;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.loader.impl.util.UrlUtil;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/** Which mixins this start applies to which classes. Settings of mods can change that. */
final class MixinTargets implements TransformedOnce.Limits {
    static final Pattern INNER_CLASS_OF_MIXIN = Pattern.compile(".*\\$[0-9a-f]{32}");
    /** Package of generated classes that get a different number at each start. */
    static final String NUMBERED = "org.spongepowered.asm.synthetic.";
    // one for inner classes of mixins, one for numbered classes
    private static final int OWN_GENERATORS = 2;
    // some mods have a copy of it
    private static final String FABRIC_ASM = ".mm.Plugin";

    private final Object processor;
    private final List<?> configs;
    private final List<?> generators;
    private final int selectedConfigs;
    private final int waitingConfigs = Mixins.getConfigs().size();
    private final Set<String> outerTargets = new HashSet<>();
    // each ends with a dot
    private final Set<String> mixinPackages = new HashSet<>();
    private final Map<String, Set<IMixinInfo>> mixins = new TreeMap<>();
    private final String fileSizes = sizesOfFiles();

    /** @throws ReflectiveOperationException if this version of Mixin keeps them differently */
    MixinTargets(IMixinTransformer mixin) throws ReflectiveOperationException {
        processor = PrivateFields.read(mixin, "processor");
        generators = (List<?>) PrivateFields.read(mixin.getExtensions(), "generators");
        configs = (List<?>) PrivateFields.read(processor, "configs");
        selectedConfigs = configs.size();
        for (Object config : configs) {
            mixinPackages.add(((IMixinConfig) config).getMixinPackage());
            Map<?, ?> targets = (Map<?, ?>) PrivateFields.read(config, "mixinMapping");
            targets.forEach((target, found) -> {
                Set<IMixinInfo> all = mixins.computeIfAbsent(dotted((String) target), name -> new TreeSet<>());
                ((List<?>) found).forEach(info -> all.add((IMixinInfo) info));
            });
        }
        mixins.keySet().forEach(target -> outerTargets.add(outer(target)));
    }

    @Override
    public boolean leavesAlone(String name) {
        // a mixin in an inner class can change the outer one as well
        return !outerTargets.contains(outer(name)) && !isInMixinPackage(name)
            // mods can add mixins while the game runs
            && configs.size() == selectedConfigs && Mixins.getConfigs().size() <= waitingConfigs;
    }

    @Override
    public boolean canGenerate(String name) {
        return name.startsWith(NUMBERED) || generators.size() > OWN_GENERATORS || INNER_CLASS_OF_MIXIN.matcher(name).matches();
    }

    private boolean isInMixinPackage(String name) {
        for (int dot = name.indexOf('.'); dot >= 0; dot = name.indexOf('.', dot + 1)) {
            if (mixinPackages.contains(name.substring(0, dot + 1))) {
                return true;
            }
        }
        return false;
    }

    private static String outer(String name) {
        int inner = name.indexOf('$');
        return inner < 0 ? name : name.substring(0, inner);
    }

    static String dotted(String name) {
        return name.replace('/', '.');
    }

    @Override
    public Object lock() {
        return processor;
    }

    /** The same if the same mixins get applied in the same order, from the same files. */
    String signature() {
        return Checksum.of(List.of(fileSizes, Checksum.of(mixins.entrySet().stream().map(entry -> entry.getKey() + " " + entry.getValue().stream()
            .map(info -> info.getConfig().getName() + ":" + info.getClassName()).collect(Collectors.joining(" "))).toList())));
    }

    // mods like Essential update and add jars of their own, which aren't in the list of mods
    private static String sizesOfFiles() {
        return KnotLoader.classPath(MixinTargets.class.getClassLoader()).stream().flatMap(loader -> Stream.of(loader.getURLs()))
            .filter(url -> url.getProtocol().equals("file")).map(url -> UrlUtil.asPath(url).toFile().length()).sorted()
            .map(String::valueOf).collect(Collectors.joining(" "));
    }

    Set<IMixinInfo> all() {
        return mixins.values().stream().flatMap(Collection::stream).collect(Collectors.toSet());
    }

    /**
     * While Fabric-ASM changes a class, it runs code of mods, which can use any other class and set up parts of the game.
     * That only works on the thread that needs the class.
     */
    Set<String> changedByModCode() {
        return all().stream().filter(mixin -> mixin.getConfig().getPlugin() != null
            && mixin.getConfig().getPlugin().getClass().getName().endsWith(FABRIC_ASM)).flatMap(mixin -> targetsOf(mixin).stream()).collect(Collectors.toSet());
    }

    static Set<String> targetsOf(IMixinInfo mixin) {
        return mixin.getTargetClasses().stream().map(MixinTargets::dotted).collect(Collectors.toSet());
    }

    /** Whether Mixin has changed one of these classes in this start. */
    static boolean anyChanged(Collection<String> classes) {
        return classes.stream().map(name -> ClassInfo.fromCache(name.replace('.', '/')))
            .anyMatch(info -> info != null && !info.getAppliedMixins().isEmpty());
    }
}
