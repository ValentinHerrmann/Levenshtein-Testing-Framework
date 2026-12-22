package io.github.valentinherrmann.levenshtein;

import static io.github.valentinherrmann.levenshtein.WrapperProperty.Existence.*;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.lang.reflect.Array;
import java.util.HashSet;
import java.util.Set;

import org.assertj.core.api.Assertions;

public final class Utils
{
    private Utils() {
    }

    /**
     * Score of a parameter whose expected type is a missing student class, when the closest method or
     * constructor is searched: higher than every other deviation, so exact and primitive/wrapper matches win.
     */
    static final int UNRESOLVED_PARAMETER_SCORE = 3;

    /**
     * Score of an array whose elements are primitive instead of the wrapper type or vice versa. From here on a
     * parameter only matches if no closer method or constructor exists: more than any sum of the scores above.
     */
    static final int BOXED_ARRAY_SCORE = 1_000;

    /** Score of a more general type, multiplied by {@link #typesUpTo(Class, Class)}. */
    static final int SUPERTYPE_SCORE = 100_000;

    /**
     * Calculates the Levenshtein distance between two strings.
     * @param s1 First string
     * @param s2 Second string
     * @return The edit distance between the two strings, or -1 if one of them is null
     */
    public static int levenshteinDistance(String s1, String s2) {
        if (s1 == null || s2 == null) {
            return -1;
        }

        int[][] dp = new int[s1.length() + 1][s2.length() + 1];

        for (int i = 0; i <= s1.length(); i++) {
            dp[i][0] = i;
        }
        for (int j = 0; j <= s2.length(); j++) {
            dp[0][j] = j;
        }

        for (int i = 1; i <= s1.length(); i++) {
            for (int j = 1; j <= s2.length(); j++) {
                if (s1.charAt(i - 1) == s2.charAt(j - 1)) {
                    dp[i][j] = dp[i - 1][j - 1];
                } else {
                    dp[i][j] = 1 + Math.min(dp[i - 1][j - 1], Math.min(dp[i - 1][j], dp[i][j - 1]));
                }
            }
        }
        return dp[s1.length()][s2.length()];
    }

    /**
     * Calculates the Levenshtein distance as percentage of the length of the longer string.
     *
     * @param expected the expected string
     * @param actual the actual string
     * @return the deviation in percent (0 for two empty strings), or -1 if one of them is null
     */
    public static double levenshteinDistancePercent(String expected, String actual) {
        if (expected == null || actual == null) {
            return -1;
        }
        int maxLength = Math.max(expected.length(), actual.length());
        if (maxLength == 0) {
            return 0;
        }
        return levenshteinDistance(expected, actual) * 100.0 / maxLength;
    }

    /**
     * Checks if names are within a specified deviation threshold.
     * @param expectedName The expected name
     * @param actualName The actual name
     * @param threshold The deviation threshold in percent (0-100)
     * @return true if the deviation is within the threshold, false otherwise
     */
    public static boolean isNameWithinDeviation(String expectedName, String actualName, int threshold) {
        if (expectedName == null || actualName == null) {
            return false;
        }
        if (expectedName.equals(actualName)) {
            return true;
        }
        return levenshteinDistancePercent(expectedName, actualName) <= threshold;
    }

    /**
     * Converts a value to the given type: returns the value itself if it already is an instance,
     * or converts between numeric types (e.g. an {@code int} result where a {@code double} is expected;
     * {@code char} counts as numeric type). A numeric conversion must not change the value beyond rounding:
     * an integral type ({@code int}, {@code long}, {@code short}, {@code byte}, {@code char}) only takes a whole
     * number within its range (2.5 or 300 do not fit into a {@code byte}, 65 becomes {@code 'A'}); a {@code float}
     * takes every {@code double} that does not overflow it. An array of a primitive type is copied into an array of
     * the wrapper type and vice versa (e.g. {@code Boolean[]} to {@code boolean[]}, also nested); a {@code null}
     * element has no primitive value.
     * Fails with a readable assertion message if no conversion is possible.
     *
     * @param val the value to convert (must not be null)
     * @param castTo the expected type
     * @return the converted value
     */
    public static Object safeCast(Object val, Class<?> castTo) {
        return safeCast(val, castTo, false);
    }

    /**
     * Like {@link #safeCast(Object, Class)}, but optionally permits {@code null}.
     *
     * @param val the value to convert
     * @param castTo the expected type
     * @param allowNull whether {@code null} is accepted (and returned)
     * @return the converted value
     */
    public static Object safeCast(Object val, Class<?> castTo, boolean allowNull) {
        if (val == null) {
            if (!allowNull) {
                throw new IllegalArgumentException(Messages.NULL_NOT_ALLOWED.get());
            }
            return null;
        }
        Object converted = convertValue(val, castTo);
        if (converted != null) {
            return converted;
        }
        // describeValueExactly: toString() of the value is student code (it may throw or be very long)
        return Assertions.fail(Messages.CAST_FAILED.format(Invocations.describeValueExactly(val),
                val.getClass().getSimpleName(), castTo.getSimpleName()));
    }

    /**
     * The conversion of {@link #safeCast(Object, Class)} without a failure.
     *
     * @param val the value (not {@code null})
     * @param castTo the target type
     * @return the value itself if it is an instance, the converted number or array, or {@code null} if the value
     *         does not fit
     */
    static Object convertValue(Object val, Class<?> castTo) {
        if (castTo == null || castTo == void.class || toWrapperType(castTo).isInstance(val)) {
            return val;
        }
        return val.getClass().isArray() ? convertArray(val, castTo) : convertNumber(val, castTo);
    }

    /**
     * Copies an array of a wrapper type into one of the primitive type or vice versa, also a nested one.
     *
     * @return the new array, or {@code null} if the types differ in more than that or a {@code null} element has
     *         no primitive value
     */
    private static Object convertArray(Object array, Class<?> castTo) {
        if (!isSameBoxed(array.getClass(), castTo)) {
            return null;
        }
        Class<?> component = castTo.getComponentType();
        Object result = Array.newInstance(component, Array.getLength(array));
        for (int i = 0; i < Array.getLength(array); i++) {
            Object element = Array.get(array, i);
            Object converted = element == null ? null : convertValue(element, component);
            if (converted == null && (element != null || component.isPrimitive())) {
                return null;
            }
            Array.set(result, i, converted);
        }
        return result;
    }

    /**
     * @param type a type
     * @return whether the type is a numeric primitive or wrapper type, or {@code char}/{@link Character}
     */
    static boolean isNumericOrChar(Class<?> type) {
        Class<?> t = toWrapperType(type);
        return t == Integer.class || t == Long.class || t == Short.class || t == Byte.class
                || t == Double.class || t == Float.class || t == Character.class;
    }

    /**
     * Converts a number or character to a numeric type (or {@code char}) as described in
     * {@link #safeCast(Object, Class)}.
     *
     * @param val the value
     * @param castTo the target type (primitive or wrapper)
     * @return the converted value, or {@code null} if the value is no number or does not fit
     */
    static Object convertNumber(Object val, Class<?> castTo) {
        Object numeric = val instanceof Character c ? Integer.valueOf(c) : val;
        if (!(numeric instanceof Number n)) {
            return null;
        }
        Class<?> target = toWrapperType(castTo);
        if (target == Double.class) {
            return n.doubleValue();
        }
        if (target == Float.class) {
            double d = n.doubleValue();
            return Double.isFinite(d) && Math.abs(d) > Float.MAX_VALUE ? null : (float) d;
        }
        long whole;
        if (n instanceof BigDecimal bd) {
            // Exact: going through doubleValue() would silently round integers beyond 2^53.
            if (bd.precision() - bd.scale() > 19) {
                return null; // more than 19 integer digits never fit a long; avoids building a huge BigInteger
            }
            BigInteger exact;
            try {
                exact = bd.toBigIntegerExact();
            }
            catch (ArithmeticException notWhole) {
                return null;
            }
            if (exact.bitLength() > 63) {
                return null;
            }
            whole = exact.longValue();
        }
        else if (n instanceof Double || n instanceof Float) {
            double d = n.doubleValue();
            if (!Double.isFinite(d) || d != Math.rint(d) || d < -0x1p63 || d >= 0x1p63) {
                return null;
            }
            whole = (long) d;
        }
        else if (n instanceof BigInteger b) {
            if (b.bitLength() > 63) {
                return null;
            }
            whole = b.longValue();
        }
        else {
            whole = n.longValue();
        }
        if (target == Long.class) return whole;
        if (target == Integer.class) return fits(whole, Integer.MIN_VALUE, Integer.MAX_VALUE) ? (int) whole : null;
        if (target == Short.class) return fits(whole, Short.MIN_VALUE, Short.MAX_VALUE) ? (short) whole : null;
        if (target == Byte.class) return fits(whole, Byte.MIN_VALUE, Byte.MAX_VALUE) ? (byte) whole : null;
        if (target == Character.class) return fits(whole, Character.MIN_VALUE, Character.MAX_VALUE) ? (char) whole : null;
        return null;
    }

    private static boolean fits(long value, long min, long max) {
        return value >= min && value <= max;
    }


    /**
     * Selects the worse existence state between two states, ignoring {@code UNCHECKED}.
     * Used to aggregate multiple property existence states into a single worst-case state.
     *
     * @param worst the current worst existence state
     * @param updated the new existence state to compare
     * @return the worse of the two existence states
     * @see WrapperProperty.Existence#worst(WrapperProperty.Existence, WrapperProperty.Existence)
     */
    public static WrapperProperty.Existence selectWorstExistence(WrapperProperty.Existence worst, WrapperProperty.Existence updated) {
        return WrapperProperty.Existence.worst(worst, updated);
    }



    /**
     * Verifies that the actual type matches or is compatible with the expected type.
     * The same type is {@code EXACT}. A primitive type and its wrapper, two numeric types, arrays of a primitive type
     * and its wrapper (e.g. {@code int[]} vs. {@code Integer[]}), and a more general type (e.g. {@code Object} for
     * {@code String} or {@code double}) are {@code DEVIATES}; anything else is {@code MISSING}.
     * Updates the type property existence state accordingly.
     *
     * @param typeWrapperProperty the wrapper property containing the expected type
     * @param actualType the actual type found via reflection
     */
    public static void verifyType(WrapperProperty<Class<?>> typeWrapperProperty, Class<?> actualType) {
        typeWrapperProperty.actual = actualType;
        Class<?> expected = typeWrapperProperty.expected;
        if (expected == null || actualType == null) {
            typeWrapperProperty.existence = MISSING;
        }
        else {
            int deviation = typeDeviation(expected, actualType);
            typeWrapperProperty.existence = deviation < 0 ? MISSING : deviation == 0 ? EXACT : DEVIATES;
        }
    }

    /**
     * How far the student's type is from the expected one. Used for attributes, return types and parameters.
     *
     * @param expected the expected type
     * @param actual the student's type
     * @return -1 if the types do not match, otherwise a score where lower is closer: 0 for the same type, 1 for a
     *         primitive type and its wrapper, 2 for two numeric types, {@value #BOXED_ARRAY_SCORE} for arrays of a
     *         primitive type and its wrapper, a multiple of {@value #SUPERTYPE_SCORE} for a more general type
     */
    static int typeDeviation(Class<?> expected, Class<?> actual) {
        if (expected.equals(actual)) {
            return 0;
        }
        if (toWrapperType(expected).equals(toWrapperType(actual))) {
            return 1;
        }
        if (isNumericDeviation(expected, actual)) {
            return 2;
        }
        if (isSameBoxed(expected, actual)) {
            return BOXED_ARRAY_SCORE;
        }
        return isMoreGeneral(expected, actual) ? SUPERTYPE_SCORE * typesUpTo(expected, actual) : -1;
    }

    /**
     * Compares the parameters of a student's method or constructor with the expected ones.
     *
     * @param expected the expected parameter types; a missing student class is {@code null}
     * @param actual the student's parameter types
     * @return -1 if the parameters cannot match, otherwise the sum of the scores of {@link #typeDeviation}, with
     *         {@value #UNRESOLVED_PARAMETER_SCORE} per reference type in place of a missing student class
     */
    static int parameterDeviation(Class<?>[] expected, Class<?>[] actual) {
        if (actual.length != expected.length) {
            return -1;
        }
        int score = 0;
        for (int i = 0; i < expected.length; i++) {
            int deviation = expected[i] != null ? typeDeviation(expected[i], actual[i])
                    : actual[i].isPrimitive() ? -1 : UNRESOLVED_PARAMETER_SCORE;
            if (deviation < 0) {
                return -1;
            }
            score += deviation;
        }
        return score;
    }

    /**
     * @return whether two types are the same if a primitive type and its wrapper count as one, also as elements of
     *         (nested) arrays, e.g. {@code boolean[]} and {@code Boolean[]}
     */
    static boolean isSameBoxed(Class<?> expected, Class<?> actual) {
        if (expected.isArray() && actual.isArray()) {
            return isSameBoxed(expected.getComponentType(), actual.getComponentType());
        }
        return toWrapperType(expected).equals(toWrapperType(actual));
    }

    /**
     * @return whether the student's type is a superclass or interface of the expected type (for a primitive type: of
     *         its wrapper), so it takes every expected value
     */
    static boolean isMoreGeneral(Class<?> expected, Class<?> actual) {
        Class<?> boxed = expected == void.class ? expected : toWrapperType(expected);
        return !actual.equals(boxed) && actual.isAssignableFrom(boxed);
    }

    /**
     * @return the number of supertypes of the expected type (including itself) that are not more general than the
     *         student's type: lower for {@code Player} than for {@code Object} if {@code Forward} is expected
     */
    private static int typesUpTo(Class<?> expected, Class<?> actual) {
        Set<Class<?>> supertypes = new HashSet<>(Set.of(Object.class));
        addSupertypes(toWrapperType(expected), supertypes);
        return (int) supertypes.stream().filter(actual::isAssignableFrom).count();
    }

    private static void addSupertypes(Class<?> type, Set<Class<?>> supertypes) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            supertypes.add(c);
            for (Class<?> i : c.getInterfaces()) {
                addSupertypes(i, supertypes);
            }
        }
    }

    /**
     * The type a value of the test is converted to before the student's code gets it: the student's type, or the
     * expected type if the student's type is more general. E.g. {@code 5} becomes {@code 5.0} for an
     * {@code Object} where {@code double} is expected, as it would for a {@code double}.
     */
    static Class<?> valueType(Class<?> expected, Class<?> actual) {
        return isMoreGeneral(expected, actual) ? expected : actual;
    }

    /**
     * @return the {@link #valueType(Class, Class)} of each parameter
     */
    static Class<?>[] valueTypes(Class<?>[] expected, Class<?>[] actual) {
        Class<?>[] types = new Class<?>[actual.length];
        for (int i = 0; i < types.length; i++) {
            types[i] = valueType(expected[i], actual[i]);
        }
        return types;
    }

    /**
     * Checks whether two types are different numeric types in either direction (e.g. {@code long} vs.
     * {@code int}, {@code Integer} vs. {@code double}). {@code boolean} and non-primitive types never qualify.
     *
     * @param expected the expected type
     * @param actual the actual type
     * @return true if both unwrap to numeric primitives (byte, short, char, int, long, float, double)
     */
    public static boolean isNumericDeviation(Class<?> expected, Class<?> actual) {
        Class<?> e = unwrapPrimitive(expected);
        Class<?> a = unwrapPrimitive(actual);
        return e.isPrimitive() && a.isPrimitive()
                && e != boolean.class && a != boolean.class
                && e != void.class && a != void.class;
    }


    /**
     * Checks if the actual primitive type can contain the expected primitive type, i.e. whether Java's widening
     * primitive conversion goes from the expected to the actual type.
     * For example, a long can contain an int, a double can contain a float, and every numeric type except
     * byte and short can contain a char.
     *
     * @param actualType the actual type to check
     * @param expectedType the expected type to verify containment for
     * @return true if actualType can contain values of expectedType, false otherwise
     */
    public static boolean canContain(Class<?> actualType, Class<?> expectedType) {
        // Unwrap primitive wrapper classes
        Class<?> actual = unwrapPrimitive(actualType);
        Class<?> expected = unwrapPrimitive(expectedType);

        if (!actual.isPrimitive() || !expected.isPrimitive()) {
            return false;
        }

        // Check if actual numeric type can contain expected numeric type
        return (actual == long.class && (expected == int.class || expected == short.class || expected == byte.class || expected == char.class)) ||
                (actual == int.class && (expected == short.class || expected == byte.class || expected == char.class)) ||
                (actual == short.class && expected == byte.class) ||
                (actual == double.class && (expected == float.class || expected == long.class || expected == int.class || expected == short.class || expected == byte.class || expected == char.class)) ||
                (actual == float.class && (expected == long.class || expected == int.class || expected == short.class || expected == byte.class || expected == char.class));
    }

    /**
     * Unwraps a primitive wrapper class to its corresponding primitive type.
     * For example, Integer.class is unwrapped to int.class.
     *
     * @param type the type to unwrap
     * @return the primitive type if type is a wrapper, otherwise the original type
     */
    public static Class<?> unwrapPrimitive(Class<?> type) {
        if (type == Integer.class) return int.class;
        if (type == Long.class) return long.class;
        if (type == Short.class) return short.class;
        if (type == Byte.class) return byte.class;
        if (type == Double.class) return double.class;
        if (type == Float.class) return float.class;
        if (type == Character.class) return char.class;
        if (type == Boolean.class) return boolean.class;
        return type;
    }

    /**
     * Converts a primitive type to its corresponding wrapper type.
     * For example, int.class is converted to Integer.class.
     *
     * @param type the type to convert
     * @return the wrapper type if type is primitive, otherwise the original type
     */
    public static Class<?> toWrapperType(Class<?> type) {
        if(type == int.class) return Integer.class;
        if(type == long.class) return Long.class;
        if(type == double.class) return Double.class;
        if(type == float.class) return Float.class;
        if(type == boolean.class) return Boolean.class;
        if(type == short.class) return Short.class;
        if(type == byte.class) return Byte.class;
        if(type == char.class) return Character.class;
        if(type == void.class) return Void.class;
        return type;
    }
}
