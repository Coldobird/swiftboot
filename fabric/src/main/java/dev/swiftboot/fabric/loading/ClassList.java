package dev.swiftboot.fabric.loading;

import dev.swiftboot.early.CachedList;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** The classes a start needed, in the order they were asked for. Only valid for the same mods. */
final class ClassList {
    /**
     * @param parents positions in the list of the classes that this one extends or implements
     * @param lambdas the ones it created, see {@link LambdaClasses#key}
     */
    record Entry(String name, boolean changed, List<Integer> parents, Set<String> lambdas) {
    }

    private static final String SEPARATOR = "\t";
    private static final String INNER_SEPARATOR = " ";

    private final CachedList file;

    ClassList(Path file, String mods) {
        this.file = new CachedList(file, () -> mods);
    }

    /** Empty without a list for these mods. */
    List<Entry> read() {
        try {
            return file.read().stream().map(ClassList::entry).toList();
        } catch (RuntimeException e) {
            // damaged, gets written again
            return List.of();
        }
    }

    private static Entry entry(String line) {
        String[] parts = line.split(SEPARATOR, -1);
        return new Entry(parts[0], Boolean.parseBoolean(parts[1]), split(parts[2]).map(Integer::valueOf).toList(), split(parts[3]).collect(Collectors.toSet()));
    }

    private static Stream<String> split(String part) {
        return part.isEmpty() ? Stream.empty() : Stream.of(part.split(INNER_SEPARATOR));
    }

    /**
     * @param changed the names of the classes, and whether they were transformed
     * @param lambdas by class name
     */
    void write(Map<String, Boolean> changed, Map<String, Set<String>> lambdas, ClassLoader loader) throws IOException {
        List<String> names = List.copyOf(changed.keySet());
        Map<String, Integer> positions = new HashMap<>();
        IntStream.range(0, names.size()).forEach(position -> positions.put(names.get(position), position));
        file.write(names.stream().map(name -> String.join(SEPARATOR, name, changed.get(name).toString(),
            parents(name, loader).map(positions::get).filter(Objects::nonNull).map(String::valueOf).collect(Collectors.joining(INNER_SEPARATOR)),
            String.join(INNER_SEPARATOR, lambdas.getOrDefault(name, Set.of())))).toList());
    }

    private static Stream<String> parents(String name, ClassLoader loader) {
        try {
            Class<?> type = Class.forName(name, false, loader);
            return Stream.concat(Stream.ofNullable(type.getSuperclass()), Stream.of(type.getInterfaces())).map(Class::getName);
        } catch (ClassNotFoundException | RuntimeException | LinkageError e) {
            // the game couldn't load it either
            return Stream.empty();
        }
    }
}
