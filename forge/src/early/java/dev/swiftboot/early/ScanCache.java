package dev.swiftboot.early;

import cpw.mods.jarhandling.SecureJar;
import cpw.mods.niofs.union.UnionFileSystem;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import net.minecraftforge.fml.loading.moddiscovery.MinecraftLocator;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.forgespi.language.ModFileScanData;

/** Caches FML's annotation scan. The result only depends on the mod file. */
final class ScanCache {
    // bump when the file format changes
    private static final String FORMAT = "1";

    private final Path file;
    private final String environment;
    private final FileIdentity identity = new FileIdentity();
    private final FutureTask<Map<String, byte[]>> stored = new FutureTask<>(this::read);
    private final Map<String, byte[]> current = new ConcurrentHashMap<>();

    ScanCache(Path file) {
        this.file = file;
        this.environment = Checksum.of(List.of(FORMAT, System.getProperty("java.class.path"), System.getProperty("legacyClassPath", "")));
    }

    void prepare(Executor workers) {
        workers.execute(stored);
    }

    /** {@code call}: ModFile.compileContent() */
    ModFileScanData load(Object[] call) throws Exception {
        ModFile mod = (ModFile) call[0];
        String key = key(mod);
        stored.run();
        byte[] cached = key == null ? null : stored.get().get(key);
        if (cached == null) {
            return null;
        }
        ModFileScanData result = ScanCodec.decode(cached);
        result.addModFileInfo(mod.getModFileInfo());
        if (!(mod.getProvider() instanceof MinecraftLocator)) {
            // what the scan sets for unsigned files, it doesn't look at the game jar
            mod.setSecurityStatus(SecureJar.Status.UNVERIFIED);
        }
        if (mod.getLoaders() != null) {
            // last step of the scan: language providers pick their mod classes from the annotations
            mod.getLoaders().forEach(loader -> loader.getFileVisitor().accept(result));
        }
        current.put(key, cached);
        return result;
    }

    Object store(Object[] call) throws IOException {
        ModFile mod = (ModFile) call[0];
        ModFileScanData result = (ModFileScanData) call[1];
        String key = key(mod);
        if (key != null && !result.getClasses().isEmpty()) {
            current.put(key, ScanCodec.encode(result));
        }
        return null;
    }

    void save() throws Exception {
        if (!stored.get().keySet().equals(current.keySet())) {
            write();
        }
        current.clear();
    }

    private String key(ModFile mod) throws IOException {
        SecureJar jar = mod.getSecureJar();
        return !jar.hasSecurityData() && jar.getRootPath().getFileSystem() instanceof UnionFileSystem files ? identity.of(files) : null;
    }

    private void write() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(bytes);
        output.writeUTF(environment);
        output.writeInt(current.size());
        for (Map.Entry<String, byte[]> result : new TreeMap<>(current).entrySet()) {
            output.writeUTF(result.getKey());
            output.writeInt(result.getValue().length);
            output.write(result.getValue());
        }
        output.writeBytes(Checksum.of(bytes.toByteArray(), bytes.size()));
        AtomicFiles.write(file, bytes.toByteArray());
    }

    private Map<String, byte[]> read() {
        try {
            byte[] bytes = Files.readAllBytes(file);
            int length = bytes.length - Checksum.LENGTH;
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes, 0, length));
            if (!Checksum.of(bytes, length).equals(new String(bytes, length, Checksum.LENGTH, StandardCharsets.ISO_8859_1))
                    || !input.readUTF().equals(environment)) {
                return Map.of();
            }
            Map<String, byte[]> results = new HashMap<>();
            for (int i = input.readInt(); i > 0; i--) {
                String key = input.readUTF();
                results.put(key, input.readNBytes(input.readInt()));
            }
            return results;
        } catch (IOException | RuntimeException e) {
            return Map.of();
        }
    }
}
