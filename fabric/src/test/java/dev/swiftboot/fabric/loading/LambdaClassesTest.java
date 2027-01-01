package dev.swiftboot.fabric.loading;

import static dev.swiftboot.TestUtil.check;

import java.io.IOException;
import java.io.InputStream;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/** Classes with written lambdas have to do the same as before. */
public final class LambdaClassesTest {
    public static void main(String[] arguments) throws Exception {
        new LambdaClassesTest().compareExamples();
        System.out.println("OK: written lambdas do the same as Java's");
    }

    private void compareExamples() throws Exception {
        String expected = run(new Examples(null));
        Map<String, Set<String>> created = LambdaRecorder.finish();
        check(expected.equals(run(new Examples(created))), "recorded lambdas act differently");
        check(expected.equals(run(new Examples(null))), "Java's lambdas act differently");
        String all = run(new Examples(Map.of()));
        check(expected.equals(all), "written lambdas act differently:\n" + expected + "\n" + all);
    }

    private String run(Examples loader) throws Exception {
        Supplier<?> example = (Supplier<?>) loader.loadClass(Example.class.getName()).getConstructor().newInstance();
        String result = String.valueOf(example.get());
        if (loader.created != null) {
            check(loader.written.size() >= 14, "only wrote " + loader.written.size());
        }
        return result;
    }

    /** Everything that a lambda can be. */
    public static class Example implements Supplier<String> {
        private final String name = "example";
        private static int calls;

        interface Greeter {
            String greet(String who);

            private String loud(String text) {
                return text.toUpperCase();
            }

            default Supplier<String> later(String who) {
                return () -> loud(greet(who));
            }

            static Greeter polite() {
                return who -> "Dear " + who;
            }
        }

        static class Child extends Example {
            @Override
            public String get() {
                Function<String, String> own = text -> "child " + text;
                // the recorder replaces this name where Java uses it
                return own.apply(parentText().get()) + " java/lang/invoke/LambdaMetafactory";
            }

            private Supplier<String> parentText() {
                return () -> "not the parent";
            }
        }

        record Pair(long first, Object second) {
        }

        protected Supplier<String> text() {
            return () -> name + calls++;
        }

        private static String join(Object first, Object second) {
            return first + "+" + second;
        }

        private int length(String text) {
            return text.length() + name.length();
        }

        @Override
        public String get() {
            List<Object> results = new ArrayList<>();
            int number = 3;
            long big = 1L << 40;
            double half = 0.5;
            Function<Integer, Integer> boxed = value -> value + number;
            IntBinaryOperator plain = (a, b) -> a * b + number;
            ToIntFunction<String> unboxed = String::length;
            Function<String, Integer> boxedResult = String::length;
            IntFunction<Object> boxedArgument = String::valueOf;
            IntFunction<String[]> array = String[]::new;
            DoubleSupplier wide = () -> big * half;
            BiFunction<Long, Object, Pair> constructor = Pair::new;
            Supplier<List<String>> list = ArrayList::new;
            Function<Object, String> bound = text -> "bound".concat((String) text);
            Function<String, String> receiver = "bound"::concat;
            Predicate<String> yes = String::isEmpty;
            BiFunction<Object, Object, String> privateMethod = Example::join;
            ToIntFunction<String> privateInstance = this::length;
            Runnable nothing = () -> calls += 2;
            Runnable dropsResult = "text"::length;
            Supplier<Supplier<String>> nested = () -> () -> name + number + big;
            Collections.addAll(results, boxed.apply(4), plain.applyAsInt(5, 6), unboxed.applyAsInt("four"), boxedResult.apply("four"),
                boxedArgument.apply(7), array.apply(2).length, wide.getAsDouble(), constructor.apply(big, "x"), list.get(), bound.apply("!"),
                receiver.apply("?"), yes.test(""), privateMethod.apply(1, 2), privateInstance.applyAsInt("abc"), nested.get().get());
            nothing.run();
            dropsResult.run();
            Greeter greeter = Greeter.polite();
            results.add(greeter.later("reader").get());
            results.add(text().get());
            Comparable<String> compared = text -> text.compareTo("m");
            results.add(compared.compareTo("a") < 0);
            results.add(getClass() == Example.class ? new Child().get() : "");
            Supplier<Object> same = null;
            for (int i = 0; i < 2; i++) {
                Supplier<Object> next = () -> "constant";
                results.add(same == null || same == next);
                same = next;
            }
            Function<String, String> needsText = String::valueOf;
            Supplier<String> givesText = ((List<String>) (List) List.of(1)).iterator()::next;
            for (Supplier<Object> wrong : List.<Supplier<Object>>of(() -> ((Function) boxed).apply("no number"),
                () -> ((Function) needsText).apply(1), () -> ((Supplier) givesText).get())) {
                try {
                    wrong.get();
                    results.add("no error");
                } catch (ClassCastException e) {
                    results.add("wrong type");
                }
            }
            return results.toString();
        }
    }

    /** Loads the examples again. */
    private static final class Examples extends ClassLoader {
        // null to record the lambdas, empty to write all of them
        private final Map<String, Set<String>> created;
        private final Map<String, byte[]> written = new ConcurrentHashMap<>();

        Examples(Map<String, Set<String>> created) {
            super(LambdaClassesTest.class.getClassLoader());
            this.created = created;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith(Example.class.getName())) {
                return super.loadClass(name, resolve);
            }
            Class<?> known = findLoadedClass(name);
            if (known != null) {
                return known;
            }
            byte[] type = written.get(name);
            if (type == null) {
                type = read(name);
                if (created == null) {
                    type = LambdaRecorder.recorded(type);
                } else {
                    LambdaClasses.Result result = LambdaClasses.write(type, created.isEmpty() ? new Everything() : created.getOrDefault(name, Set.of()));
                    written.putAll(result.lambdas());
                    type = result.type();
                }
            }
            return defineClass(name, type, 0, type.length);
        }

        private byte[] read(String name) throws ClassNotFoundException {
            try (InputStream file = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                return file.readAllBytes();
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }

    private static final class Everything extends AbstractSet<String> {
        @Override
        public boolean contains(Object key) {
            return true;
        }

        @Override
        public Iterator<String> iterator() {
            return Collections.emptyIterator();
        }

        @Override
        public int size() {
            return 1;
        }
    }
}
