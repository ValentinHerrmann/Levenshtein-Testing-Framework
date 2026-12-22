package io.github.valentinherrmann.levenshtein;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.fail;

/**
 * The overrides and the recorded calls of a {@link Mock} or {@link StaticMock}. Methods are identified by their
 * {@linkplain MethodWrapper#signatureKey(java.lang.reflect.Method) signature key}. Safe for calls from several threads.
 */
final class MockState {

    private final Map<String, Replacement> overrides = new ConcurrentHashMap<>();
    private final Map<String, Recorded> recorded = new ConcurrentHashMap<>();
    /** The array elements that the recorded calls of one method keep at most, so that recursion stays affordable. */
    static final long MAX_COPIED_ELEMENTS = 10_000_000;

    /** A method replaced by a function of the test. */
    record Replacement(MethodWrapper<?, ?> wrapper, Function<Object[], Object> function) {

        /**
         * Runs the function like the method: with the arguments in the types the wrapper expects, and with its result
         * converted to the student's return type, or to the expected one if the student's is more general. Changes
         * of a converted array argument are copied back into the passed array.
         */
        Object apply(Class<?> returnType, Object[] args) throws Throwable {
            Object[] converted = convertArguments(args, wrapper.getParamTypes(), false);
            Object result = Invocations.withArraysCopiedBack(args, converted, () -> function.apply(converted));
            if (returnType == void.class) {
                return null;
            }
            if (result == null && returnType.isPrimitive()) {
                throw new IllegalStateException("The override of " + wrapper.actualToString()
                        + " returned null, but the method returns " + returnType.getSimpleName() + ".");
            }
            Class<?> expected = wrapper.getExpectedReturnType(); // not null: the method was found
            return Utils.safeCast(result, Utils.valueType(expected, returnType), true);
        }
    }

    /**
     * The calls of one method: their number and the arguments of the first {@value Mock#MAX_RECORDED_CALLS}, fewer if
     * {@link #MAX_COPIED_ELEMENTS} is reached ({@code incomplete}).
     */
    private static final class Recorded {
        private long count;
        private boolean incomplete;
        private long elementsLeft = MAX_COPIED_ELEMENTS;
        private final List<Object[]> first = new ArrayList<>();

        synchronized void add(Object[] args) {
            count++;
            if (incomplete || first.size() >= Mock.MAX_RECORDED_CALLS) {
                return;
            }
            long elements = Invocations.countElements(args);
            if (elements > elementsLeft) {
                incomplete = true;
                return;
            }
            elementsLeft -= elements;
            first.add(Invocations.copyArrays(args));
        }

        synchronized boolean incomplete() {
            return incomplete;
        }

        synchronized long count() {
            return count;
        }

        synchronized List<Object[]> first() {
            return new ArrayList<>(first);
        }
    }

    void override(String key, MethodWrapper<?, ?> method, Function<Object[], Object> function) {
        overrides.put(key, new Replacement(method, function));
    }

    /** @return the override of a method, or {@code null} */
    Replacement override(String key) {
        return overrides.get(key);
    }

    void record(String key, Object[] args) {
        recorded.computeIfAbsent(key, k -> new Recorded()).add(args);
    }

    void resetCalls() {
        recorded.clear();
    }

    long callCount(String key) {
        Recorded calls = recorded.get(key);
        return calls == null ? 0 : calls.count();
    }

    /** @see Mock#calls(MethodWrapper) */
    List<Object[]> calls(String key, MethodWrapper<?, ?> method) {
        Recorded calls = recorded.get(key);
        if (calls != null && calls.incomplete()) {
            fail(Messages.MOCK_ARGUMENTS_NOT_RECORDED.format(method.actualToString(),
                    method.getParentClassWrapper().getExpectedName(), MAX_COPIED_ELEMENTS));
        }
        return recordedCalls(key, method);
    }

    private List<Object[]> recordedCalls(String key, MethodWrapper<?, ?> method) {
        Recorded calls = recorded.get(key);
        if (calls == null) {
            return new ArrayList<>();
        }
        Class<?>[] expected = method.getParamTypes();
        List<Object[]> result = new ArrayList<>();
        for (Object[] args : calls.first()) {
            result.add(convertArguments(args, expected, true));
        }
        return result;
    }

    /** @see Mock#assertCalled(MethodWrapper, int, Supplier) */
    void assertCalled(String key, MethodWrapper<?, ?> method, int times, Supplier<String> context) {
        long count = callCount(key);
        if (count == times) {
            return;
        }
        String message = Messages.MOCK_CALL_COUNT.format(method.actualToString(),
                method.getParentClassWrapper().getExpectedName(), times, count);
        List<Object[]> arguments = recordedCalls(key, method);
        if (!arguments.isEmpty()) {
            String list = arguments.stream()
                    .limit(Invocations.MAX_ELEMENTS)
                    .map(args -> "(" + Invocations.describeArguments(args) + ")")
                    .collect(Collectors.joining(", "));
            long shown = Math.min(arguments.size(), Invocations.MAX_ELEMENTS);
            String more = count > shown ? ", … (+" + (count - shown) + ")" : "";
            message += "\n" + Messages.MOCK_RECORDED_CALLS.format(list + more);
        }
        fail(Invocations.withContext(context, message));
    }

    /**
     * @param lenient whether a value that does not fit its expected type is kept as passed (for reports) instead
     *                of failing (for overrides, which rely on the expected types)
     */
    private static Object[] convertArguments(Object[] args, Class<?>[] expectedTypes, boolean lenient) {
        Object[] converted = args.clone();
        if (expectedTypes.length != converted.length) {
            return converted;
        }
        for (int i = 0; i < converted.length; i++) {
            Object value = converted[i];
            if (value == null) {
                continue;
            }
            if (lenient && Utils.convertValue(value, expectedTypes[i]) == null) {
                continue;
            }
            converted[i] = Utils.safeCast(value, expectedTypes[i], true);
        }
        return converted;
    }
}
