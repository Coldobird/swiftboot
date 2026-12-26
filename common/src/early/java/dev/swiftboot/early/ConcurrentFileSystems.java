package dev.swiftboot.early;

import dev.swiftboot.agent.Hooks;
import java.lang.reflect.Field;
import java.nio.file.spi.FileSystemProvider;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Makes the mod loader's file system providers safe to use from several threads. They keep open file systems in plain
 * maps that are also read without a lock.
 */
final class ConcurrentFileSystems {
    private static final List<String> SCHEMES = List.of("union", "jij", "path");

    private ConcurrentFileSystems() {
    }

    static void enable() throws Throwable {
        for (FileSystemProvider provider : FileSystemProvider.installedProviders()) {
            if (SCHEMES.contains(provider.getScheme())) {
                Field field = mapField(provider.getClass());
                Map<?, ?> current = (Map<?, ?>) TrustedLookup.get().unreflectGetter(field).invoke(provider);
                // the providers modify the map under its own lock, and re-read the field once they hold it
                synchronized (current) {
                    TrustedLookup.replace(provider, field, new ConcurrentHashMap<>(current));
                }
            }
        }
        System.getProperties().put(Hooks.CONCURRENT_MAPS, true);
    }

    private static Field mapField(Class<?> provider) throws NoSuchFieldException {
        for (Class<?> type = provider; type != FileSystemProvider.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getName().equals("fileSystems") && field.getType() == Map.class) {
                    return field;
                }
            }
        }
        throw new NoSuchFieldException(provider.getName() + ".fileSystems");
    }
}
