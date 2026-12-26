package dev.swiftboot.early;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Checks a jar's entry list for anything that could make Connector treat it as a Fabric mod. */
final class FabricJars {
    private static final String FORGE_METADATA = "META-INF/mods.toml";
    private static final String FABRIC_METADATA = "fabric.mod.json";
    // in the mods.toml of Fabric mods that only want to tell Forge users to install Connector
    private static final String PLACEHOLDER = "connector:placeholder";

    private FabricJars() {
    }

    /** Only false when certain. Connector handles everything else. */
    static Boolean mayBeFabric(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            if (zip.getEntry(FABRIC_METADATA) == null) {
                return zip.stream().anyMatch(FabricJars::isVersioned);
            }
            ZipEntry forge = zip.getEntry(FORGE_METADATA);
            if (forge == null) {
                return true;
            }
            try (InputStream content = zip.getInputStream(forge)) {
                String text = new String(content.readAllBytes(), StandardCharsets.UTF_8);
                return text.contains(PLACEHOLDER) || text.contains("\\u");
            }
        } catch (IOException | UnsupportedOperationException e) {
            return true;
        }
    }

    private static boolean isVersioned(ZipEntry entry) {
        return entry.getName().startsWith("META-INF/versions/") && entry.getName().endsWith(FABRIC_METADATA);
    }
}
