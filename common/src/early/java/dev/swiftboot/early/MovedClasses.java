package dev.swiftboot.early;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Finds classes that a mod moves from a parent loader to the game's loader while the game starts, and classes that extend
 * them. Loaded before the move, they would use the parent's copy forever and not fit the moved classes.
 */
final class MovedClasses {
    private final ClassLoader game;
    private final OwnPackages packagesBefore;
    private final Set<String> names = ConcurrentHashMap.newKeySet();

    MovedClasses(ClassLoader game, OwnPackages packagesBefore) {
        this.game = game;
        this.packagesBefore = packagesBefore;
    }

    // Java loads the classes a class extends first
    void loaded(Class<?> type) {
        if (type.getClassLoader() == game && (!packagesBefore.contain(type.getName()) || extendsMoved(type))) {
            names.add(type.getName());
        }
    }

    boolean contain(String name) {
        return names.contains(name);
    }

    private boolean extendsMoved(Class<?> type) {
        return Stream.concat(Stream.ofNullable(type.getSuperclass()), Stream.of(type.getInterfaces())).map(Class::getName).anyMatch(names::contains);
    }
}
