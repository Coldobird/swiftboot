package dev.swiftboot.fabric.loading;

import dev.swiftboot.early.AtomicFiles;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.CRC32;

/**
 * The classes as Mixin left them at an earlier start. Only valid for the same mods and mixins.
 *
 * @param signature see {@link MixinTargets#signature}
 * @param classes by name
 * @param generated classes without a file that the changed ones need
 * @param variableClasses names of MixinExtras classes that create the ones for shared local variables
 */
record ChangedClasses(String signature, Map<String, byte[]> classes, Map<String, byte[]> generated, Set<String> variableClasses) {
    static final ChangedClasses NONE = new ChangedClasses("", Map.of(), Map.of(), Set.of());

    /** @return {@link #NONE} without a complete file for these mods */
    static ChangedClasses read(Path file, String mods) {
        try {
            byte[] content = Files.readAllBytes(file);
            DataInputStream data = new DataInputStream(new ByteArrayInputStream(content));
            if (data.readLong() != checksum(content) || !data.readUTF().equals(mods)) {
                return NONE;
            }
            String signature = data.readUTF();
            Map<String, byte[]> classes = classes(data);
            Map<String, byte[]> generated = classes(data);
            Set<String> variableClasses = new TreeSet<>();
            for (int left = data.readInt(); left > 0; left--) {
                variableClasses.add(data.readUTF());
            }
            return new ChangedClasses(signature, classes, generated, variableClasses);
        } catch (IOException e) {
            // missing or damaged, gets written again
            return NONE;
        }
    }

    void write(Path file, String mods) throws IOException {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(content);
        data.writeLong(0);
        data.writeUTF(mods);
        data.writeUTF(signature);
        for (Map<String, byte[]> types : List.of(classes, generated)) {
            data.writeInt(types.size());
            for (Map.Entry<String, byte[]> type : types.entrySet()) {
                data.writeUTF(type.getKey());
                data.writeInt(type.getValue().length);
                data.write(type.getValue());
            }
        }
        data.writeInt(variableClasses.size());
        for (String name : variableClasses) {
            data.writeUTF(name);
        }
        byte[] complete = content.toByteArray();
        ByteBuffer.wrap(complete).putLong(checksum(complete));
        AtomicFiles.write(file, complete);
    }

    // of everything after the checksum itself
    private static long checksum(byte[] content) {
        CRC32 checksum = new CRC32();
        checksum.update(content, Long.BYTES, content.length - Long.BYTES);
        return checksum.getValue();
    }

    private static Map<String, byte[]> classes(DataInputStream data) throws IOException {
        int count = data.readInt();
        Map<String, byte[]> classes = new LinkedHashMap<>(count * 2);
        for (int i = 0; i < count; i++) {
            classes.put(data.readUTF(), data.readNBytes(data.readInt()));
        }
        return classes;
    }
}
