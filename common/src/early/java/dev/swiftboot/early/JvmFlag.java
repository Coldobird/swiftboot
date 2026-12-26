package dev.swiftboot.early;

import java.io.File;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;
import sun.misc.Unsafe;

/**
 * A flag of the running JVM. HotSpot exports tables describing its own data for debuggers, and those contain the flag
 * addresses.
 */
final class JvmFlag {
    private static final Unsafe UNSAFE = TrustedLookup.unsafe();
    private static final int MAX_NAME_LENGTH = 256;
    // cached because Java 17 only opens a library once
    private static Tables tables;

    private final long address;

    private JvmFlag(long address) {
        this.address = address;
    }

    /** Empty if there's no boolean flag with this name. Throws on untested Java versions. */
    static Optional<JvmFlag> find(String name) throws Throwable {
        return findFlag(name).filter(flag -> flag.isOn() == (UNSAFE.getByte(flag.address) == 1));
    }

    /** A size flag, in bytes. Throws on untested Java versions. */
    static JvmFlag size(String name) throws Throwable {
        return findFlag(name).orElseThrow(() -> new NoSuchFieldException(name));
    }

    private static synchronized Optional<JvmFlag> findFlag(String name) throws Throwable {
        int java = Runtime.version().feature();
        if (java != 17 && java != 21 || UNSAFE.addressSize() != Long.BYTES) {
            throw new UnsupportedOperationException("Java " + java + " with addresses of " + UNSAFE.addressSize() + " bytes");
        }
        if (tables == null) {
            tables = new Tables(java);
        }
        long size = tables.sizeOf("JVMFlag");
        long first = UNSAFE.getLong(tables.field("JVMFlag", "flags", true));
        long count = UNSAFE.getLong(tables.field("JVMFlag", "numFlags", true));
        long nameOffset = tables.field("JVMFlag", "_name", false);
        long valueOffset = tables.field("JVMFlag", "_addr", false);
        for (long i = 0; i < count; i++) {
            long flag = first + i * size;
            if (name.equals(readString(UNSAFE.getLong(flag + nameOffset)))) {
                return Optional.of(new JvmFlag(UNSAFE.getLong(flag + valueOffset)));
            }
        }
        return Optional.empty();
    }

    boolean isOn() {
        return UNSAFE.getByteVolatile(null, address) != 0;
    }

    void set(boolean on) {
        UNSAFE.putByteVolatile(null, address, (byte) (on ? 1 : 0));
    }

    long bytes() {
        return UNSAFE.getLongVolatile(null, address);
    }

    void setBytes(long size) {
        UNSAFE.putLongVolatile(null, address, size);
    }

    private static String readString(long address) {
        if (address == 0) {
            return null;
        }
        byte[] text = new byte[MAX_NAME_LENGTH];
        int length = 0;
        for (byte next; length < MAX_NAME_LENGTH && (next = UNSAFE.getByte(address + length)) != 0; length++) {
            text[length] = next;
        }
        return new String(text, 0, length, StandardCharsets.US_ASCII);
    }

    /** HotSpot's vmStructs tables (types and fields) */
    private static final class Tables {
        private final Object library;
        private final MethodHandle find;

        Tables(int java) throws Throwable {
            MethodHandles.Lookup lookup = TrustedLookup.get();
            Class<?> type = Class.forName("jdk.internal.loader.NativeLibrary");
            Path file = file();
            if (java == 17) {
                Class<?> libraries = Class.forName("jdk.internal.loader.NativeLibraries");
                Object raw = lookup.findStatic(libraries, "rawNativeLibraries", MethodType.methodType(libraries, Class.class, boolean.class))
                    .invoke(Object.class, false);
                library = lookup.findVirtual(libraries, "loadLibrary", MethodType.methodType(type, Class.class, File.class))
                    .invoke(raw, Object.class, file.toFile());
            } else {
                Class<?> libraries = Class.forName("jdk.internal.loader.RawNativeLibraries");
                Object raw = lookup.findStatic(libraries, "newInstance", MethodType.methodType(libraries, MethodHandles.Lookup.class)).invoke(lookup);
                library = lookup.findVirtual(libraries, "load", MethodType.methodType(type, Path.class)).invoke(raw, file);
            }
            find = lookup.findVirtual(type, "find", MethodType.methodType(long.class, String.class));
        }

        // the JVM library we're running in; opening it again just returns a handle
        private static Path file() {
            Path home = Path.of(System.getProperty("java.home"));
            return Stream.of("bin/server/jvm.dll", "lib/server/libjvm.so", "lib/server/libjvm.dylib")
                .map(home::resolve).filter(Files::isRegularFile).findFirst()
                .orElseThrow(() -> new UnsupportedOperationException("unknown virtual machine in " + home));
        }

        long sizeOf(String type) throws Throwable {
            long nameOffset = value("gHotSpotVMTypeEntryTypeNameOffset");
            long stride = value("gHotSpotVMTypeEntryArrayStride");
            long entry = value("gHotSpotVMTypes");
            for (String name; (name = readString(UNSAFE.getLong(entry + nameOffset))) != null; entry += stride) {
                if (name.equals(type)) {
                    return UNSAFE.getLong(entry + value("gHotSpotVMTypeEntrySizeOffset"));
                }
            }
            throw new NoSuchFieldException(type);
        }

        /** Address of a static field, or the offset of an instance field. */
        long field(String type, String field, boolean isStatic) throws Throwable {
            long typeOffset = value("gHotSpotVMStructEntryTypeNameOffset");
            long nameOffset = value("gHotSpotVMStructEntryFieldNameOffset");
            long stride = value("gHotSpotVMStructEntryArrayStride");
            long entry = value("gHotSpotVMStructs");
            for (String name; (name = readString(UNSAFE.getLong(entry + typeOffset))) != null; entry += stride) {
                if (name.equals(type) && field.equals(readString(UNSAFE.getLong(entry + nameOffset)))) {
                    return UNSAFE.getLong(entry + value(isStatic ? "gHotSpotVMStructEntryAddressOffset" : "gHotSpotVMStructEntryOffsetOffset"));
                }
            }
            throw new NoSuchFieldException(type + "." + field);
        }

        private long value(String symbol) throws Throwable {
            long address = (long) find.invoke(library, symbol);
            if (address == 0) {
                throw new NoSuchFieldException(symbol);
            }
            return UNSAFE.getLong(address);
        }
    }
}
