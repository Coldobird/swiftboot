package dev.swiftboot.fabric.loading;

import java.lang.invoke.CallSite;
import java.lang.invoke.LambdaConversionException;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandleInfo;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import org.objectweb.asm.ClassReader;

/** Stands in for {@link LambdaMetafactory} while a start is recorded, to find out which lambdas it creates. */
public final class LambdaRecorder {
    private static final String JAVA = "java/lang/invoke/LambdaMetafactory";
    // kind of a constant that refers to a name
    private static final int TEXT = 8;
    private static final byte[] JAVA_NAME = constant(JAVA);
    private static final byte[] OWN_NAME = constant(LambdaRecorder.class.getName().replace('.', '/'));
    private static final Map<String, Set<String>> CREATED = new ConcurrentHashMap<>();
    private static volatile boolean recording = true;

    private LambdaRecorder() {
    }

    /** By class name, see {@link LambdaClasses#key}. Records nothing after this. */
    static Map<String, Set<String>> finish() {
        recording = false;
        Map<String, Set<String>> created = Map.copyOf(CREATED);
        CREATED.clear();
        return created;
    }

    /** Lets a class create its lambdas through the methods below. Returns the same array if it can't. */
    static byte[] recorded(byte[] type) {
        // names are only stored once in a class, and everything else refers to them by number
        int start = ByteSearch.indexOf(type, JAVA_NAME);
        if (start < 0 || hasText(type, start)) {
            return type;
        }
        byte[] changed = new byte[type.length - JAVA_NAME.length + OWN_NAME.length];
        System.arraycopy(type, 0, changed, 0, start);
        System.arraycopy(OWN_NAME, 0, changed, start, OWN_NAME.length);
        int end = start + JAVA_NAME.length;
        System.arraycopy(type, end, changed, start + OWN_NAME.length, type.length - end);
        return changed;
    }

    // whether the class also has this name as a text, for example to look for lambdas in other classes
    private static boolean hasText(byte[] type, int name) {
        ClassReader reader = new ClassReader(type);
        return IntStream.range(1, reader.getItemCount()).map(reader::getItem)
            .anyMatch(item -> item > 0 && type[item - 1] == TEXT && reader.getItem(reader.readUnsignedShort(item)) == name + 1);
    }

    // how a class file stores a name: its kind, length and text
    private static byte[] constant(String text) {
        byte[] bytes = new byte[text.length() + 3];
        bytes[0] = 1;
        bytes[1] = (byte) (text.length() >> 8);
        bytes[2] = (byte) text.length();
        System.arraycopy(text.getBytes(StandardCharsets.US_ASCII), 0, bytes, 3, text.length());
        return bytes;
    }

    /** Called by Java when a class creates a lambda for the first time. */
    public static CallSite metafactory(MethodHandles.Lookup caller, String method, MethodType factory, MethodType erased, MethodHandle code,
        MethodType types) throws LambdaConversionException {
        if (recording) {
            record(caller, method, factory, code);
        }
        return LambdaMetafactory.metafactory(caller, method, factory, erased, code, types);
    }

    private static void record(MethodHandles.Lookup caller, String method, MethodType factory, MethodHandle code) {
        try {
            MethodHandleInfo target = caller.revealDirect(code);
            CREATED.computeIfAbsent(caller.lookupClass().getName(), name -> ConcurrentHashMap.newKeySet()).add(LambdaClasses.key(method,
                factory.descriptorString(), target.getDeclaringClass().getName().replace('.', '/'), target.getName(), target.getMethodType().descriptorString()));
        } catch (IllegalArgumentException | SecurityException e) {
            // stays a normal lambda
        }
    }

    public static CallSite altMetafactory(MethodHandles.Lookup caller, String method, MethodType factory, Object... arguments)
        throws LambdaConversionException {
        return LambdaMetafactory.altMetafactory(caller, method, factory, arguments);
    }
}
