package dev.swiftboot.fabric.loading;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

public final class LibJfShortcutTest {
    public static void main(String[] args) {
        IMixinTransformer mixin = transformer("mixed ");
        IMixinTransformer libJf = transformer("patched ");
        LibJfShortcut shortcut = new LibJfShortcut(mixin, libJf, List.of("net/minecraft/class_3262", "method_14405", "gr\u00f6\u00dfe"));
        expect(shortcut, "something else", "mixed something else");
        expect(shortcut, "", "mixed ");
        expect(shortcut, "net/minecraft/class_326", "mixed net/minecraft/class_326");
        expect(shortcut, "x net/minecraft/class_3262", "patched x net/minecraft/class_3262");
        expect(shortcut, "nnet/minecraft/class_3262;", "patched nnet/minecraft/class_3262;");
        expect(shortcut, "calls method_14405()", "patched calls method_14405()");
        expect(shortcut, "calls gr\u00f6\u00dfe()", "patched calls gr\u00f6\u00dfe()");
        expect(shortcut, null, null);
        System.out.println("OK: LibJF only gets classes that contain one of its names");
    }

    private static void expect(IMixinTransformer transformer, String original, String expected) {
        byte[] bytes = original == null ? null : original.getBytes(StandardCharsets.UTF_8);
        byte[] result = transformer.transformClassBytes("name", "name", bytes);
        String actual = result == null ? null : new String(result, StandardCharsets.UTF_8);
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(expected + " but got " + actual);
        }
    }

    private static IMixinTransformer transformer(String prefix) {
        return (IMixinTransformer) Proxy.newProxyInstance(
            LibJfShortcutTest.class.getClassLoader(),
            new Class<?>[] {IMixinTransformer.class},
            (proxy, method, arguments) -> {
                if (!method.getName().equals("transformClassBytes")) {
                    throw new UnsupportedOperationException(method.getName());
                }
                byte[] original = (byte[]) arguments[2];
                return original == null ? null : (prefix + new String(original, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
            });
    }
}
