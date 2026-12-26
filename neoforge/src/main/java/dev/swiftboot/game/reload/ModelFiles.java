package dev.swiftboot.game.reload;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/** Caches the list of model files during a reload. Several mods search every pack for them again. */
public final class ModelFiles {
    private static final String ALL_MODELS = "models/";
    private static final String PROBE = "x";
    private static final String PROBE_FILE = PROBE + ".json";
    private static volatile ModelFiles current;

    private final Map<ResourceLocation, Resource> all;
    private final Map<String, Map<ResourceLocation, Resource>> byFolder = new ConcurrentHashMap<>();

    private ModelFiles(Map<ResourceLocation, Resource> all) {
        this.all = all;
    }

    public static void set(Map<ResourceLocation, Resource> allModels) {
        current = new ModelFiles(allModels);
    }

    public static void clear() {
        current = null;
    }

    /** Same as {@code lister.listMatchingResources(resources)}. Don't modify the returned map. */
    public static Map<ResourceLocation, Resource> list(FileToIdConverter lister, ResourceManager resources) {
        ModelFiles files = current;
        String probe = lister.idToFile(ResourceLocation.withDefaultNamespace(PROBE)).getPath();
        if (files == null || !probe.startsWith(ALL_MODELS) || !probe.endsWith(PROBE_FILE)) {
            return lister.listMatchingResources(resources);
        }
        return files.inFolder(probe.substring(0, probe.length() - PROBE_FILE.length()));
    }

    private Map<ResourceLocation, Resource> inFolder(String folder) {
        return folder.equals(ALL_MODELS) ? all : byFolder.computeIfAbsent(folder, this::select);
    }

    private Map<ResourceLocation, Resource> select(String folder) {
        Map<ResourceLocation, Resource> selected = new LinkedHashMap<>();
        all.forEach((file, resource) -> {
            if (file.getPath().startsWith(folder)) {
                selected.put(file, resource);
            }
        });
        return selected;
    }
}
