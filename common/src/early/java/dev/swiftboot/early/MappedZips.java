package dev.swiftboot.early;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Has {@link NativeCode} unpack what the game reads from mods while it starts. Java's own zip file system does it whenever
 * something is out of the ordinary, and always after the start, because Windows does not let anyone replace a mapped file.
 */
final class MappedZips {
    /** A zip that is hardly read is not worth opening a second time. */
    private static final int READS_BEFORE_OPENING = 3;
    private static final int LARGEST_ENTRY = 32 << 20;
    private static final int FROM_THE_FILE = 1;
    private static final int NOT_OPENED = -1;

    private static final class Zip {
        private final AtomicInteger reads = new AtomicInteger();
        private volatile int file = NOT_OPENED;
    }

    private final Map<Object, Zip> zips = new ConcurrentHashMap<>();
    private final VarHandle path;
    private final VarHandle start;
    private final VarHandle type;
    private final VarHandle header;
    private final VarHandle packedSize;
    private final VarHandle size;
    private final VarHandle method;
    private final VarHandle checksum;
    /** Reading an entry can load a class of this mod, which is an entry too. */
    private final ThreadLocal<Boolean> busy = ThreadLocal.withInitial(() -> false);
    private volatile boolean finished;

    MappedZips() throws ReflectiveOperationException {
        ClassLoader loader = ClassLoader.getPlatformClassLoader();
        Class<?> zip = Class.forName("jdk.nio.zipfs.ZipFileSystem", false, loader);
        Class<?> entry = Class.forName("jdk.nio.zipfs.ZipFileSystem$Entry", false, loader);
        MethodHandles.Lookup lookup = TrustedLookup.get();
        path = lookup.findVarHandle(zip, "zfpath", Path.class);
        start = lookup.findVarHandle(zip, "locpos", long.class);
        type = lookup.findVarHandle(entry, "type", int.class);
        header = lookup.findVarHandle(entry, "locoff", long.class);
        packedSize = lookup.findVarHandle(entry, "csize", long.class);
        size = lookup.findVarHandle(entry, "size", long.class);
        method = lookup.findVarHandle(entry, "method", int.class);
        checksum = lookup.findVarHandle(entry, "crc", long.class);
    }

    /** The content of an entry, or null if Java has to read it. */
    InputStream read(FileSystem zip, Object entry) {
        if (finished || busy.get()) {
            return null;
        }
        busy.set(true);
        try {
            return unpack(zip, entry);
        } finally {
            busy.set(false);
        }
    }

    private InputStream unpack(FileSystem zip, Object entry) {
        long length = (long) size.get(entry);
        long at = (long) header.get(entry);
        if ((int) type.get(entry) != FROM_THE_FILE || at < 0 || length < 0 || length > LARGEST_ENTRY) {
            return null;
        }
        int file = file(zip);
        if (file == NOT_OPENED) {
            return null;
        }
        byte[] content = NativeCode.readEntry(file, (long) start.get(zip) + at, (long) packedSize.get(entry), (int) length, (int) method.get(entry),
            (int) (long) checksum.get(entry));
        return content == null ? null : new ByteArrayInputStream(content);
    }

    private int file(FileSystem zip) {
        Zip known = zips.computeIfAbsent(zip, key -> new Zip());
        if (finished) {
            zips.remove(zip);
            return NOT_OPENED;
        }
        int reads = known.reads.incrementAndGet();
        if (reads < READS_BEFORE_OPENING) {
            return NOT_OPENED;
        }
        if (reads == READS_BEFORE_OPENING) {
            Path file = (Path) path.get(zip);
            // Windows can't overwrite a file that is mapped, and mods write other zips themselves
            if (file.getFileSystem() == FileSystems.getDefault() && file.toString().endsWith(".jar")) {
                known.file = NativeCode.openZip(file.toAbsolutePath().toString());
            }
        }
        // Threads that come while the file is being opened let Java read.
        return known.file;
    }

    /** The game has started. */
    void finish() {
        finished = true;
        zips.clear();
        NativeCode.closeZips();
    }
}
