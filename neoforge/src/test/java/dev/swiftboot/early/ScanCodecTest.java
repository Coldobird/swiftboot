package dev.swiftboot.early;

import static dev.swiftboot.TestUtil.modJars;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Array;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.neoforged.fml.loading.modscan.ModClassVisitor;
import net.neoforged.neoforgespi.language.ModFileScanData;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;

/** Encodes and decodes the scan results of real mods. */
public final class ScanCodecTest {
    private int classes;
    private int annotations;
    private long size;
    private long decoding;

    public static void main(String[] args) throws IOException {
        ScanCodecTest test = new ScanCodecTest();
        for (Path jar : modJars()) {
            test.check(jar);
        }
        System.out.println("OK: " + test.classes + " classes and " + test.annotations + " annotations identical, "
            + test.size / 1024 + " KiB, decoded in " + test.decoding / 1_000_000 + " ms");
    }

    private void check(Path jar) throws IOException {
        ModFileScanData expected = scan(jar);
        byte[] bytes = ScanCodec.encode(expected);
        long start = System.nanoTime();
        ModFileScanData actual = ScanCodec.decode(bytes);
        decoding += System.nanoTime() - start;
        size += bytes.length;
        classes += expected.getClasses().size();
        annotations += expected.getAnnotations().size();
        same(expected.getClasses(), actual.getClasses(), jar);
        same(expected.getAnnotations(), actual.getAnnotations(), jar);
    }

    private static ModFileScanData scan(Path jar) throws IOException {
        ModFileScanData result = new ModFileScanData();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements(); ) {
                ZipEntry entry = entries.nextElement();
                if (entry.getName().endsWith(".class")) {
                    try (InputStream input = zip.getInputStream(entry)) {
                        ModClassVisitor visitor = new ModClassVisitor();
                        new ClassReader(input).accept(visitor, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
                        visitor.buildData(result.getClasses(), result.getAnnotations());
                    } catch (IllegalArgumentException e) {
                        // FML skips these too
                    }
                }
            }
        }
        return result;
    }

    private static void same(Object expected, Object actual, Path jar) {
        if (!isSame(expected, actual)) {
            throw new AssertionError(jar + ": expected " + expected + " but got " + actual);
        }
    }

    // Stricter than equals: also checks set and map order, collection types and array contents.
    private static boolean isSame(Object expected, Object actual) {
        if (expected == null || actual == null) {
            return expected == actual;
        }
        if (expected.getClass() != actual.getClass()) {
            return false;
        }
        return switch (expected) {
            case ModFileScanData.ClassData type -> type.equals(actual) && isSame(type.interfaces(), ((ModFileScanData.ClassData) actual).interfaces());
            case ModFileScanData.AnnotationData annotation -> {
                ModFileScanData.AnnotationData other = (ModFileScanData.AnnotationData) actual;
                yield isSame(annotation.annotationType(), other.annotationType()) && annotation.targetType() == other.targetType()
                    && isSame(annotation.clazz(), other.clazz()) && isSame(annotation.memberName(), other.memberName())
                    && isSame(annotation.annotationData(), other.annotationData());
            }
            case Set<?> values -> isSameSequence(values.iterator(), ((Set<?>) actual).iterator());
            case List<?> values -> isSameSequence(values.iterator(), ((List<?>) actual).iterator());
            case Map<?, ?> values -> isSameSequence(values.keySet().iterator(), ((Map<?, ?>) actual).keySet().iterator())
                && isSameSequence(values.values().iterator(), ((Map<?, ?>) actual).values().iterator());
            case Type type -> type.equals(actual) && type.getSort() == ((Type) actual).getSort() && type.getDescriptor().equals(((Type) actual).getDescriptor());
            default -> expected.getClass().isArray() ? isSameArray(expected, actual) : expected.equals(actual);
        };
    }

    private static boolean isSameArray(Object expected, Object actual) {
        boolean same = Array.getLength(expected) == Array.getLength(actual);
        for (int i = 0; same && i < Array.getLength(expected); i++) {
            same = Array.get(expected, i).equals(Array.get(actual, i));
        }
        return same;
    }

    private static boolean isSameSequence(Iterator<?> expected, Iterator<?> actual) {
        while (expected.hasNext() && actual.hasNext()) {
            if (!isSame(expected.next(), actual.next())) {
                return false;
            }
        }
        return !expected.hasNext() && !actual.hasNext();
    }
}
