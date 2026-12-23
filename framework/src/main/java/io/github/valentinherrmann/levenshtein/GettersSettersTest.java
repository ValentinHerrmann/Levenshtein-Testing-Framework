package io.github.valentinherrmann.levenshtein;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import java.util.function.Predicate;

import static io.github.valentinherrmann.levenshtein.Utils.isNumericDeviation;
import static io.github.valentinherrmann.levenshtein.Utils.safeCast;
import static io.github.valentinherrmann.levenshtein.Utils.toWrapperType;

/**
 * Tests the getter and/or setter of one attribute with several sample values in up to three subtests:
 * setter -> attribute, attribute -> getter and setter -> getter. Every applicable subtest runs with every sample
 * value; the first failing case is reported as {@link Failure} block, followed by the number of failed cases.
 *
 * <p>Values are compared by content ({@link Invocations#sameContent(Object, Object)}, so arrays and
 * {@link StringBuilder}s work). The student code gets a copy of each array or text
 * ({@link Invocations#copyContent(Object)}) and the sample keeps the expected content, so a change in place is
 * noticed. If {@link LevenshteinSettings#isGettersSettersRequireSameObject()} is set, a reference value must also be
 * the very object the student code got. A case that fails only because a different
 * object was stored or returned gets a hint, and a failed case whose content differs is shown in preference to it.
 * Generated sample values fit the student's numeric types (e.g. whole numbers if the student declared {@code int}
 * instead of {@code double}); sample values passed by the author are used as they are. Without own sample values and
 * setter condition, a type that attribute, getter and setter share is used instead of a non-matching expected one
 * (see {@link #sharedOtherType}).</p>
 *
 * @see ClassWrapper#testGettersSetters(AttributeWrapper, MethodWrapper[])
 */
final class GettersSettersTest {

    /** Marks a value that cannot be converted. */
    private static final Object MISFIT = new Object();

    private final ClassWrapper<?> classWrapper;
    private final AttributeWrapper<?, ?> attribute;
    private final MethodWrapper<?, ?> getter;
    private final MethodWrapper<?, ?> setter;
    private final Predicate<Object> setterCondition;

    /** The type the author of the test expects. */
    private final Class<?> expectedType;

    /** The type to use instead of the expected one, see {@link #sharedOtherType}, or {@code null}. */
    private final Class<?> otherType;

    /**
     * The type in which values are compared: the expected type, or the student's type if attribute, getter and
     * setter share one that only differs in boxing (e.g. {@code Boolean[]} for {@code boolean[]}). Then no array is
     * copied on its way, so the same-object setting works.
     */
    private final Class<?> valueType;

    /**
     * The values to set; {@code null} if none can be generated for the attribute's type (then only the
     * current value is compared with the getter).
     */
    private final List<Object> samples;

    /** Why the constructor could not be called, if a test object was created without it. */
    private AssertionError constructorFailure;

    private Failure firstFailure;
    private int failedCases;
    private int totalCases;

    @SuppressWarnings("unchecked")
    GettersSettersTest(ClassWrapper<?> classWrapper, AttributeWrapper<?, ?> attribute, List<?> sampleValues,
                       Predicate<?> setterCondition, MethodWrapper<?, ?>... gettersSetters) {
        if (attribute == null) {
            throw new IllegalArgumentException("testGettersSetters needs an attribute wrapper");
        }
        MethodWrapper<?, ?> foundGetter = null;
        MethodWrapper<?, ?> foundSetter = null;
        for (MethodWrapper<?, ?> m : gettersSetters == null ? new MethodWrapper<?, ?>[0] : gettersSetters) {
            int paramCount = m == null ? -1 : m.getParamTypes().length;
            if (paramCount == 0 && foundGetter == null) {
                foundGetter = m;
            }
            else if (paramCount == 1 && foundSetter == null) {
                foundSetter = m;
            }
            else {
                throw new IllegalArgumentException("testGettersSetters takes at most one getter (no parameters) and one "
                        + "setter (one parameter), but got " + (m == null ? "null" : m.expectedToString()));
            }
        }
        if (foundGetter == null && foundSetter == null) {
            throw new IllegalArgumentException("testGettersSetters needs a getter (no parameters) and/or a setter (one parameter)");
        }
        if (setterCondition != null && foundSetter == null) {
            throw new IllegalArgumentException("testGettersSetters: a setter condition needs a setter");
        }
        if (attribute.getExpectedType() == null) {
            // the attribute's type is a student class that is missing: the attribute cannot be used
            attribute.verifyExistence(true);
        }
        this.classWrapper = classWrapper;
        this.expectedType = attribute.getExpectedType();
        // own sample values and conditions are written for the expected type
        this.otherType = sampleValues == null && setterCondition == null
                ? sharedOtherType(attribute, foundGetter, foundSetter) : null;
        this.attribute = otherType == null ? attribute : attribute.expecting(otherType);
        this.getter = otherType == null || foundGetter == null ? foundGetter : foundGetter.expecting(otherType);
        this.setter = otherType == null || foundSetter == null ? foundSetter : foundSetter.expecting(otherType);
        this.setterCondition = (Predicate<Object>) setterCondition;

        List<Class<?>> types = studentTypes().distinct().toList();
        this.valueType = types.size() == 1 && Utils.isSameBoxed(this.attribute.getExpectedType(), types.get(0))
                ? types.get(0) : this.attribute.getExpectedType();

        List<Object> values = sampleValues != null ? new ArrayList<>(sampleValues) : generateFittingSamples();
        if (values == null && setter != null) {
            throw new IllegalArgumentException("testGettersSetters cannot generate sample values for the type "
                    + attribute.getExpectedType().getSimpleName() + " of attribute " + attribute.getExpectedName()
                    + "; pass them with testGettersSetters(attribute, List.of(...), ...)");
        }
        if (values != null) {
            if (rejectsNull()) {
                values.removeIf(Objects::isNull);
            }
            if (values.isEmpty()) {
                throw new IllegalArgumentException("testGettersSetters needs at least one (usable) sample value");
            }
            values.replaceAll(v -> arrayAs(v, valueType));
        }
        this.samples = values;
    }

    /**
     * The student's type if the only mistake is that attribute, getter and setter consistently have another type than
     * expected (e.g. {@code String} for {@code double}). The test then runs as if that type were expected.
     *
     * @return the type, or {@code null} if the elements are used as expected: one of them has a usable type or is not
     *         found at all, their types differ, or no sample values can be generated
     */
    private static Class<?> sharedOtherType(AttributeWrapper<?, ?> attribute, MethodWrapper<?, ?> getter, MethodWrapper<?, ?> setter) {
        Class<?> type = attribute.actualFieldType();
        try {
            if (generateSamples(type) == null || (setter != null && generateSamples(attribute.getExpectedType()) == null)) {
                return null; // the second case is a mistake of the test, reported for every student
            }
        }
        catch (LinkageError e) {
            return null; // an enum of the student that cannot be initialized
        }
        boolean shared = attribute.foundWithOtherType() && hasOtherType(getter, type) && hasOtherType(setter, type);
        return shared ? type : null;
    }

    /**
     * @return whether the method is missing only because its return type (getter) or parameter (setter) is
     *         {@code type}, or is not tested; {@code false} if the method found is the one of another wrapper. A method
     *         taken under another common name counts as missing, so that setting does not change the result.
     */
    private static boolean hasOtherType(MethodWrapper<?, ?> method, Class<?> type) {
        if (method == null) {
            return true;
        }
        MethodWrapper<?, ?> other = method.expecting(type);
        boolean getter = method.getParamTypes().length == 0;
        // not method.foundWithOtherType(): that decides what the report shows, which is stricter
        return (method.getOverallExistence() == WrapperProperty.Existence.MISSING || method.foundByOtherName)
                && other.getOverallExistence() != WrapperProperty.Existence.MISSING
                && (getter ? other.actualReturnType() : other.getActualParamTypes()[0]) == type
                && !isExpectedElsewhere(other);
    }

    /**
     * @return whether another method wrapper of the class expects the found method: its name with as many parameters
     *         (e.g. {@code setMinSpeed} found for {@code setMaxSpeed}), or exactly this overload of a setter
     *         ({@code setPrice(String)} found for {@code setPrice(double)})
     */
    private static boolean isExpectedElsewhere(MethodWrapper<?, ?> method) {
        String found = method.getActualName();
        boolean otherName = !found.equals(method.getExpectedName());
        boolean setter = method.getParamTypes().length > 0;
        String signature = MethodWrapper.signatureKey(method.actualMethod());
        return method.getParentClassWrapper().getMethodWrappers().stream()
                .anyMatch(w -> w instanceof MethodWrapper<?, ?> m
                        && (otherName && found.equals(m.getExpectedName()) && m.getParamTypes().length == method.getParamTypes().length
                            || setter && signature.equals(m.expectedSignatureKey())));
    }

    /**
     * Five different values (the first one not the type's default) to catch hard-coded getters and setters
     * that ignore their argument; reference types additionally get {@code null}.
     *
     * @return the sample values, or {@code null} if the type is not supported
     */
    static List<Object> generateSamples(Class<?> type) {
        Class<?> t = toWrapperType(type);
        List<Object> values;
        if (t == Integer.class) values = List.of(7, -3, 42, 1, 0);
        else if (t == Long.class) values = List.of(7L, -3L, 42L, 1L, 0L);
        else if (t == Short.class) values = List.of((short) 7, (short) -3, (short) 42, (short) 1, (short) 0);
        else if (t == Byte.class) values = List.of((byte) 7, (byte) -3, (byte) 42, (byte) 1, (byte) 0);
        else if (t == Double.class) values = List.of(2.5, -1.25, 42.0, 0.5, 0.0);
        else if (t == Float.class) values = List.of(2.5f, -1.25f, 42.0f, 0.5f, 0.0f);
        else if (t == Character.class) values = List.of('a', 'Z', '7', 'x', '_');
        else if (t == Boolean.class) values = List.of(true, false, true, false, true);
        else if (t == String.class) values = List.of("Alpha", "beta", "", "Gamma 42", "x");
        else if (t != null && t.isEnum() && t.getEnumConstants().length > 0) {
            Object[] constants = t.getEnumConstants();
            List<Object> cycled = new ArrayList<>();
            for (int i = 0; i < Math.max(5, constants.length); i++) {
                cycled.add(constants[i % constants.length]);
            }
            values = cycled;
        }
        else return null;
        List<Object> result = new ArrayList<>(values);
        if (!type.isPrimitive()) {
            result.add(null);
        }
        return result;
    }

    /**
     * Generates sample values for the expected type that survive the student's numeric types unchanged, so a
     * deviating numeric type (e.g. {@code float} or {@code int} instead of {@code double}) only costs the structural
     * point. If the values for the expected type do not fit, the values for one of the student's types are used
     * (converted to the expected type); if none fit completely, the fitting values for the expected type remain.
     *
     * @return the sample values, or {@code null} if the type is not supported
     */
    private List<Object> generateFittingSamples() {
        Class<?> expected = attribute.getExpectedType();
        List<Object> generated = generateSamples(expected);
        if (generated == null) {
            return null;
        }
        List<Class<?>> numericDeviations = studentTypes().filter(t -> isNumericDeviation(expected, t)).toList();
        if (numericDeviations.isEmpty() || generated.stream().allMatch(v -> fits(v, numericDeviations))) {
            return generated;
        }
        for (Class<?> studentType : numericDeviations) {
            List<Object> candidate = generateSamples(studentType);
            if (candidate == null) {
                continue;
            }
            List<Object> converted = new ArrayList<>();
            for (Object v : candidate) {
                converted.add(convert(v, expected));
            }
            if (!converted.contains(MISFIT) && converted.stream().allMatch(v -> fits(v, numericDeviations))) {
                return converted;
            }
        }
        List<Object> fitting = new ArrayList<>(generated);
        fitting.removeIf(v -> !fits(v, numericDeviations));
        return fitting;
    }

    private static Object convert(Object value, Class<?> type) {
        try {
            return value == null ? null : safeCast(value, type, true);
        }
        catch (AssertionError e) {
            return MISFIT;
        }
    }

    /**
     * @return an array converted to the type; any other value, and an array that does not fit, unchanged
     */
    private static Object arrayAs(Object value, Class<?> type) {
        Object converted = isArray(value) ? convert(value, type) : value;
        return converted == MISFIT ? value : converted;
    }

    private static boolean isArray(Object value) {
        return value != null && value.getClass().isArray();
    }

    /**
     * @return whether the value comes back unchanged after a conversion into each of the types
     */
    private boolean fits(Object value, List<Class<?>> types) {
        if (value == null) {
            return true;
        }
        for (Class<?> type : types) {
            Object back = convert(convert(value, type), attribute.getExpectedType());
            if (back == MISFIT || !Objects.equals(back, value)) {
                return false;
            }
        }
        return true;
    }

    /**
     * @return the types of the student's field, getter return value and setter parameter that exist
     */
    private Stream<Class<?>> studentTypes() {
        return Stream.of(attribute.actualFieldType(),
                        getter == null ? null : getter.actualReturnType(),
                        setter == null ? null : setter.getActualParamTypes()[0])
                .filter(Objects::nonNull);
    }

    /**
     * @return whether one of the student's types involved is primitive, so {@code null} cannot be used
     */
    private boolean rejectsNull() {
        Class<?> field = attribute.actualFieldType();
        Class<?> getterType = getter == null ? null : getter.actualReturnType();
        Class<?> setterType = setter == null ? null : setter.getActualParamTypes()[0];
        return expectedType.isPrimitive()
                || (field != null && field.isPrimitive())
                || (getterType != null && getterType.isPrimitive())
                || (setterType != null && setterType.isPrimitive());
    }

    /**
     * Runs all applicable subtests with all sample values and fails with the {@link Failure} block of the first
     * failing case (the first stack overflow or out of memory error if there is one, see
     * {@link Failure#isResourceError(Throwable)}), followed by the number of failed cases. If an object was
     * created without constructor, a failed case fails with the failure of the constructor instead: its fields are
     * not initialized, so the getter or setter need not be at fault.
     */
    void run() {
        if (setter != null) {
            setterToAttribute();
        }
        if (getter != null) {
            attributeToGetter();
        }
        if (getter != null && setter != null) {
            setterToGetter();
        }
        if (firstFailure != null) {
            if (constructorFailure != null) {
                throw constructorFailure;
            }
            throw firstFailure.cases(failedCases, totalCases).error();
        }
    }

    /**
     * Counts a checked case and remembers the first failure, or the first stack overflow or out of memory error.
     *
     * @param failure the failure of the case, or {@code null} if it passed
     */
    private void record(Failure failure) {
        totalCases++;
        if (failure != null) {
            failedCases++;
            if (Failure.replaces(firstFailure, firstFailure != null && firstFailure.isResourceError(),
                    failure.isResourceError()) || showsContentInstead(failure)) {
                firstFailure = failure.textsOnly(); // a later case may change the values in place
            }
        }
    }

    /**
     * @return whether the failure shows a difference in content while the kept one only shows another object
     *         (with the same-object setting, the kept block could read e.g. {@code Expected: []}, {@code Actual: []})
     */
    private boolean showsContentInstead(Failure failure) {
        return isOtherObjectOnly(firstFailure) && !isOtherObjectOnly(failure);
    }

    private static boolean isOtherObjectOnly(Failure failure) {
        return failure.hint() == Messages.GETTERS_SETTERS_OTHER_OBJECT_HINT;
    }

    private String scenario(Messages label) {
        return Messages.GETTERS_SETTERS_SCENARIO.format(label.get(), attribute.getExpectedName());
    }

    /**
     * @return a new default object. If the student uses the other type in the constructor as well, the test cannot
     *         call it: then an object without constructor, unless the value set by the constructor is needed. Only
     *         if the constructor used for the default object fails as not implemented for this reason
     */
    private Object newObject() {
        try {
            return classWrapper.getObj(true);
        }
        catch (AssertionError e) {
            if (otherType != null && !attribute.isFinal() && classWrapper.getConstructorWrappers().stream()
                    .anyMatch(c -> c instanceof ConstructorWrapper<?> constructor && constructor.hasThrown(e)
                            && constructor.missingOnlyBecauseOf(expectedType, otherType))) {
                constructorFailure = e;
                return classWrapper.newObjWithoutConstructor();
            }
            throw e;
        }
    }

    private void setterToAttribute() {
        Object obj = newObject();
        String scenario = scenario(Messages.GETTERS_SETTERS_SETTER_TO_ATTRIBUTE);
        for (Object value : samples) {
            Failure misfit = setterMisfit(scenario, value);
            if (misfit != null) {
                record(misfit);
                continue;
            }
            boolean valid = isValid(value);
            Object old = normalize(attribute.getValueAs(obj, valueType));
            Object before = valid ? null : Invocations.copyContent(old);
            Object passed = Invocations.copyContent(value);
            Throwable thrown = callSetter(obj, passed);
            Object after = normalize(attribute.getValueAs(obj, valueType));
            if (valid) {
                record(checkStored(scenario, value, passed, thrown, after));
            }
            else {
                // the attribute itself: another StringBuilder with the old text was stored by the setter, not rejected
                boolean sameText = !Invocations.isText(after) || after.equals(old);
                record(checkRejected(scenario, value, before, thrown, after, sameText && matches(after, old, before)));
            }
        }
    }

    private void attributeToGetter() {
        Object obj = newObject();
        String scenario = scenario(Messages.GETTERS_SETTERS_ATTRIBUTE_TO_GETTER);
        if (samples == null || attribute.isFinal()) {
            // no values can be set: compare the current value only
            Object current = normalize(attribute.getValueAs(obj, valueType));
            Object content = Invocations.copyContent(current);
            record(checkReturned(scenario, content, current, callGetter(obj)));
            return;
        }
        for (Object value : samples) {
            attribute.verifyExistence(true);
            Class<?> fieldType = Utils.valueType(attribute.getExpectedType(), attribute.actualFieldType());
            if ((value instanceof Number || isArray(value)) && convert(value, fieldType) == MISFIT) {
                // the sample does not fit the student's attribute: this case fails, the others still run
                record(Failure.of(getter).scenario(scenario).input(attribute.getExpectedName() + " = " + show(value))
                        .actualText(Messages.ATTRIBUTE_VALUE_DOES_NOT_FIT.format(attribute.getExpectedName(),
                                attribute.getParentClassWrapper().getExpectedName(),
                                Invocations.describeValueExactly(value), fieldType.getSimpleName())));
                continue;
            }
            Object passed = Invocations.copyContent(value);
            attribute.setValue(obj, passed);
            record(checkReturned(scenario, normalize(value), normalize(passed), callGetter(obj)));
        }
    }

    private void setterToGetter() {
        Object obj = newObject();
        String scenario = scenario(Messages.GETTERS_SETTERS_SETTER_TO_GETTER);
        for (Object value : samples) {
            Failure misfit = setterMisfit(scenario, value);
            if (misfit != null) {
                record(misfit);
                continue;
            }
            boolean valid = isValid(value);
            GetterResult before = callGetter(obj);
            Object valueOld = normalize(before.value());
            Object valueBefore = valid ? null : Invocations.copyContent(valueOld);
            Object passed = Invocations.copyContent(value);
            Throwable thrown = callSetter(obj, passed);
            GetterResult after = callGetter(obj);
            Throwable getterThrown = before.thrown() != null ? before.thrown() : after.thrown();
            if (getterThrown != null) {
                // nothing to compare: the case fails with the exception of the getter
                record(Failure.of(getter).scenario(scenario).input(name(setter) + "(" + show(value) + ")")
                        .thrown(getterThrown));
                continue;
            }
            Object valueAfter = normalize(after.value());
            record(valid ? checkStored(scenario, value, passed, thrown, valueAfter)
                    : checkRejected(scenario, value, valueBefore, thrown, valueAfter,
                            matches(valueAfter, valueOld, valueBefore)));
        }
    }

    /**
     * @param value the sample, whose content must be stored
     * @param passed the copy of it that the setter got
     * @return the failure, or {@code null} if the setter stored the value
     */
    private Failure checkStored(String scenario, Object value, Object passed, Throwable thrown, Object after) {
        if (thrown != null) {
            return setterFailure(scenario, value).expected(value).thrown(thrown);
        }
        Object expected = normalize(value);
        if (!matches(after, normalize(passed), expected)) {
            return withObjectHint(setterFailure(scenario, value).expected(value).actual(after), expected, after);
        }
        return null;
    }

    /**
     * @param before the content of the old value, taken before the setter ran
     * @param unchanged whether {@code after} counts as the old value
     * @return the failure, or {@code null} if the setter rejected the value
     */
    private Failure checkRejected(String scenario, Object value, Object before, Throwable thrown, Object after,
                                  boolean unchanged) {
        if (thrown != null || unchanged) {
            return null;
        }
        return setterFailure(scenario, value)
                .expectedText(Messages.GETTERS_SETTERS_EXPECT_REJECTED.format(show(before))).actual(after);
    }

    private Failure setterFailure(String scenario, Object value) {
        return Failure.of(setter).scenario(scenario).input(name(setter) + "(" + show(value) + ")");
    }

    /**
     * @param expected the content the attribute had before the call
     * @param object the attribute's value itself, which the getter may have changed
     * @return the failure, or {@code null} if the getter returned the expected value and did not change the attribute
     */
    private Failure checkReturned(String scenario, Object expected, Object object, GetterResult returned) {
        if (returned.thrown() != null) {
            return getterFailure(scenario, expected).thrown(returned.thrown());
        }
        Object actual = normalize(returned.value());
        if (!matches(actual, object, expected)) {
            return withObjectHint(getterFailure(scenario, expected).actual(actual), expected, actual);
        }
        if (!Invocations.sameContent(object, expected)) { // a right copy was returned, but the attribute changed
            return getterFailure(scenario, expected)
                    .actualText(Messages.GETTERS_SETTERS_ATTRIBUTE_CHANGED.format(show(actual), show(object)));
        }
        return null;
    }

    private Failure getterFailure(String scenario, Object attributeValue) {
        return Failure.of(getter).scenario(scenario)
                .input(attribute.getExpectedName() + " = " + show(attributeValue)).expected(attributeValue);
    }

    /**
     * @return the failure of a sample that does not fit the parameter type of the student's setter (e.g. {@code 0.1}
     *         for an {@code int}), or {@code null} if it fits
     */
    private Failure setterMisfit(String scenario, Object value) {
        Class<?> paramType = setterValueType();
        if (convert(value, paramType) != MISFIT) {
            return null;
        }
        return Failure.of(setter).scenario(scenario).input(name(setter) + "(" + show(value) + ")")
                .actualText(Messages.ARGUMENT_DOES_NOT_FIT.format(1, Invocations.describeValueExactly(value),
                        paramType.getSimpleName(), setter.actualToString()));
    }

    /**
     * @return the type the values for the setter are converted to, see {@link Utils#valueType(Class, Class)}
     */
    private Class<?> setterValueType() {
        setter.verifyExistence(true);
        return Utils.valueType(setter.getParamTypes()[0], setter.getActualParamTypes()[0]);
    }

    /**
     * Calls the setter; an exception of the student code is returned instead of thrown.
     */
    private Throwable callSetter(Object obj, Object value) {
        Class<?> paramType = setterValueType();
        Object argument = value == null ? null : safeCast(value, paramType, true); // a misfit fails the test
        try {
            setter.invokeRaw(obj, argument);
            return null;
        }
        catch (Throwable t) {
            rethrowIfCriticalExceptAssertion(t);
            return t;
        }
    }

    /**
     * Calls the getter; an exception of the student code is returned instead of thrown.
     */
    private GetterResult callGetter(Object obj) {
        getter.verifyExistence(true);
        try {
            return new GetterResult(getter.invokeRaw(obj), null);
        }
        catch (Throwable t) {
            rethrowIfCriticalExceptAssertion(t);
            return new GetterResult(null, t);
        }
    }

    /**
     * Like {@link Invocations#rethrowIfCritical(Throwable)}, but an {@link AssertionError} (also one of another
     * thread, see {@link Invocations#unwrap(Throwable)}) is kept: the getter or setter exists (checked before the
     * call), so it comes from the student code (e.g. {@code assert}) and is reported as the outcome of the case
     * instead of aborting all subtests.
     */
    private static void rethrowIfCriticalExceptAssertion(Throwable t) {
        if (!(Invocations.unwrap(t) instanceof AssertionError)) {
            Invocations.rethrowIfCritical(t);
        }
    }

    /** The value returned by the getter, or the exception it threw. */
    private record GetterResult(Object value, Throwable thrown) {
    }

    /**
     * Evaluates the setter condition; a condition that throws (e.g. on {@code null}) marks the value invalid.
     */
    private boolean isValid(Object value) {
        if (setterCondition == null) {
            return true;
        }
        try {
            return setterCondition.test(arrayAs(value, attribute.getExpectedType())); // it is written for that type
        }
        catch (ClassCastException e) {
            throw new IllegalArgumentException("testGettersSetters: the setter condition cannot handle the sample value "
                    + show(value) + " of type " + value.getClass().getSimpleName(), e);
        }
        catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Converts a value to the {@link #valueType} (usually the expected type), so e.g. {@code int} and {@code double}
     * values compare equal.
     */
    private Object normalize(Object value) {
        return value == null ? null : safeCast(value, valueType, true);
    }

    /**
     * Compares a value read back with the content it must have. The object itself may have been changed in place by the
     * student code, so it only counts as object.
     *
     * @param object the object the student code got or had; it is required if
     *               {@link LevenshteinSettings#isGettersSettersRequireSameObject()} is set
     * @param content the content to compare with, which the student code cannot change
     */
    private static boolean matches(Object actual, Object object, Object content) {
        return Invocations.sameContent(actual, content)
                && (!LevenshteinSettings.isGettersSettersRequireSameObject() || same(actual, object));
    }

    private static String name(MethodWrapper<?, ?> m) {
        String actual = m.getActualName();
        return actual != null ? actual : m.getExpectedName();
    }

    /**
     * Compares by content (arrays element by element, a {@link StringBuilder} by its text), or by identity for
     * reference values (also a {@link StringBuilder} and a string) if
     * {@link LevenshteinSettings#isGettersSettersRequireSameObject()} is set.
     */
    static boolean same(Object a, Object b) {
        if (LevenshteinSettings.isGettersSettersRequireSameObject() && !(isValueType(a) && isValueType(b))) {
            return a == b;
        }
        return Invocations.sameContent(a, b);
    }

    /**
     * Adds {@link Messages#GETTERS_SETTERS_OTHER_OBJECT_HINT} if the values (which are not {@link #same}) are
     * different objects and only the very same object counts.
     */
    private static Failure withObjectHint(Failure failure, Object expected, Object actual) {
        return differsOnlyAsObject(expected, actual) ? failure.hint(Messages.GETTERS_SETTERS_OTHER_OBJECT_HINT) : failure;
    }

    /**
     * @return whether two values that are not {@link #same} fail only because they are different objects: equal
     *         content with the same-object setting, or objects of a class whose {@code equals} compares identity
     */
    static boolean differsOnlyAsObject(Object expected, Object actual) {
        if (expected == null || actual == null) {
            return false;
        }
        if (LevenshteinSettings.isGettersSettersRequireSameObject() && Invocations.sameContent(expected, actual)) {
            return true;
        }
        return expected.getClass() == actual.getClass() && !expected.getClass().isArray() && !Invocations.isText(expected)
                && comparesIdentity(expected.getClass());
    }

    /**
     * @return whether the class uses {@link Object#equals(Object)}, i.e. compares objects by identity
     */
    private static boolean comparesIdentity(Class<?> type) {
        try {
            return type.getMethod("equals", Object.class).getDeclaringClass() == Object.class;
        }
        catch (NoSuchMethodException | SecurityException e) {
            return false;
        }
    }

    /**
     * @return whether the value is always compared by value (primitive wrappers, strings, enums)
     */
    private static boolean isValueType(Object value) {
        return value instanceof Number || value instanceof Character || value instanceof Boolean
                || value instanceof String || value instanceof Enum<?>;
    }

    private static String show(Object value) {
        return Invocations.describeValue(value);
    }
}
