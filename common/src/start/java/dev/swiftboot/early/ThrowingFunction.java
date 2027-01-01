package dev.swiftboot.early;

import java.util.function.Function;

/**
 * Function that can throw the checked exceptions of the call it replaces, so the caller's own error handling still
 * works.
 */
@FunctionalInterface
interface ThrowingFunction<A, B> {
    B apply(A argument) throws Throwable;

    static <A, B> Function<A, B> unchecked(ThrowingFunction<A, B> function) {
        return argument -> {
            try {
                return function.apply(argument);
            } catch (Throwable error) {
                throw ThrowingFunction.<RuntimeException>sneakyThrow(error);
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> E sneakyThrow(Throwable error) throws E {
        throw (E) error;
    }
}
