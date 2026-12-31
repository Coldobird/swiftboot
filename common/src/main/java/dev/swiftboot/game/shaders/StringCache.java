package dev.swiftboot.game.shaders;

import dev.swiftboot.game.GameLog;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.FutureTask;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** String cache in a single file, loaded in the background. Saving keeps only the entries used in this launch. */
final class StringCache {
    private static final int FORMAT = 2;
    // save after this long without new entries
    private static final long SAVE_DELAY_MILLIS = 10_000;

    private final Path file;
    private final long saveDelayMillis;
    private final FutureTask<Map<String, byte[]>> stored = new FutureTask<>(this::read);
    private final Map<String, byte[]> used = new ConcurrentHashMap<>();
    private volatile long lastAdded;
    private Thread writer;

    StringCache(Path file) {
        this(file, SAVE_DELAY_MILLIS);
    }

    // for tests
    StringCache(Path file, long saveDelayMillis) {
        this.file = file;
        this.saveDelayMillis = saveDelayMillis;
        start(stored, "Swiftboot shader cache");
    }

    String find(String key) {
        byte[] cached = used.get(key);
        if (cached == null) {
            cached = stored().get(key);
        }
        if (cached == null) {
            return null;
        }
        try {
            String text = new String(unpack(cached), StandardCharsets.UTF_8);
            used.put(key, cached);
            return text;
        } catch (IOException e) {
            return null;
        }
    }

    void add(String key, String text) {
        used.put(key, pack(text.getBytes(StandardCharsets.UTF_8)));
        lastAdded = System.currentTimeMillis();
        scheduleWrite();
    }

    private Map<String, byte[]> stored() {
        try {
            return stored.get();
        } catch (Exception e) {
            return Map.of();
        }
    }

    private Map<String, byte[]> read() {
        try {
            byte[] bytes = Files.readAllBytes(file);
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes));
            if (input.readInt() != FORMAT || input.readLong() != checksum(bytes, 12)) {
                return Map.of();
            }
            Map<String, byte[]> texts = new ConcurrentHashMap<>();
            for (int i = input.readInt(); i > 0; i--) {
                String key = input.readUTF();
                texts.put(key, input.readNBytes(input.readInt()));
            }
            return texts;
        } catch (IOException | RuntimeException e) {
            return Map.of();
        }
    }

    private synchronized void scheduleWrite() {
        if (writer == null) {
            writer = start(this::writeAfterDelay, "Swiftboot shader writer");
        }
    }

    private void writeAfterDelay() {
        try {
            for (long wait = saveDelayMillis; wait > 0; wait = lastAdded + saveDelayMillis - System.currentTimeMillis()) {
                Thread.sleep(wait);
            }
            synchronized (this) {
                writer = null;
            }
            write();
        } catch (InterruptedException | IOException e) {
            GameLog.problem("Could not save the shader cache", e);
        }
    }

    private void write() throws IOException {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(content);
        Map<String, byte[]> current = Map.copyOf(used);
        output.writeInt(current.size());
        for (Map.Entry<String, byte[]> text : current.entrySet()) {
            output.writeUTF(text.getKey());
            output.writeInt(text.getValue().length);
            output.write(text.getValue());
        }
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "shaders", ".tmp");
        try {
            byte[] bytes = content.toByteArray();
            try (DataOutputStream target = new DataOutputStream(Files.newOutputStream(temporary))) {
                target.writeInt(FORMAT);
                target.writeLong(checksum(bytes, 0));
                target.write(bytes);
            }
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static long checksum(byte[] bytes, int from) {
        CRC32 checksum = new CRC32();
        checksum.update(bytes, from, bytes.length - from);
        return checksum.getValue();
    }

    private static byte[] pack(byte[] bytes) {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        try (DeflaterOutputStream output = new DeflaterOutputStream(packed, deflater)) {
            output.write(bytes);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            deflater.end();
        }
        return packed.toByteArray();
    }

    private static byte[] unpack(byte[] packed) throws IOException {
        try (InflaterInputStream input = new InflaterInputStream(new ByteArrayInputStream(packed))) {
            return input.readAllBytes();
        }
    }

    private static Thread start(Runnable work, String name) {
        Thread thread = new Thread(work, name);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }
}
