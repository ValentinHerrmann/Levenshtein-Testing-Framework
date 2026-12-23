package io.github.valentinherrmann.levenshtein;


import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static io.github.valentinherrmann.levenshtein.Utils.*;
import static io.github.valentinherrmann.levenshtein.WrapperProperty.Existence.*;
import static org.assertj.core.api.Assertions.fail;

/**
 * Wrapper for class methods that verifies their existence, name, return type, parameter types, and modifiers
 * using Levenshtein distance for fuzzy name matching.
 *
 * @param <T> the type of the class containing the method
 * @param <R> the expected return type of the method
 */
public class MethodWrapper<T, R> extends Wrapper<T>
{
    /**
     * The expected parameter types as specified; student classes are only resolved when the method is checked.
     */
    private final TypeRef[] paramRefs;

    /**
     * The expected return type as specified ({@code null} if none was given).
     */
    private final TypeRef returnRef;

    /**
     * The resolved expected parameter types; a missing student class is {@code null}. Set when the method is
     * checked (immediately if all types are fixed classes).
     */
    private Class<?>[] paramTypes;

    /**
     * Wrapper for the expected and actual parameter types.
     */
    private final WrapperProperty<Class<?>[]> params;

    /**
     * Wrapper for the expected and actual return type.
     */
    private final WrapperProperty<Class<?>> returnType;

    /**
     * The actual method found via reflection.
     */
    private Method method;

    /**
     * A method with the expected name (within the threshold; otherwise also the expected number of parameters)
     * whose parameter types do not match, if {@link #method} is missing: only shown in {@link #toString()}, never
     * used. A method that another wrapper accepts is not taken, unless only this one expects exactly its name.
     */
    private Method otherTypes;

    /**
     * Set for the wrappers of {@link #expecting}: another name and another type are two mistakes, so such a wrapper
     * does not take a getter or setter under another common name.
     */
    private boolean noOtherAccessorNames;

    /**
     * Whether {@link #method} was taken under another common name (see {@link #otherAccessor}): without that setting
     * the method would be missing. Set when the method is checked.
     */
    boolean foundByOtherName;

    /** Splits the name of a getter or setter; an attribute name that starts with a lower-case letter is none ({@code issue}). */
    private static final Pattern ACCESSOR = Pattern.compile("(get|is|set)([^\\p{Ll}].*)");

    /**
     * Constructs a new MethodWrapper for verifying a class method.
     *
     * @param parentClass the class wrapper containing this method
     * @param expectedName the expected name of the method
     * @param expectedReturnType the expected return type of the method
     * @param paramTypes the expected parameter types for the method
     * @param modifiers the expected modifiers (e.g., "public", "static")
     */
    public MethodWrapper(ClassWrapper<T> parentClass, String expectedName, Class<R> expectedReturnType, Class<?>[] paramTypes, String... modifiers) {
        this(parentClass, expectedName, TypeRef.ofNullableClass(expectedReturnType), TypeRef.ofAll(paramTypes), modifiers);
    }

    /**
     * Constructs a new MethodWrapper whose parameter types may include student classes. Each parameter type is a
     * {@link Class}, a {@link ClassWrapper} (e.g. {@code ClassWrapper.reference("Guitarist", "band")}) or a
     * {@link Supplier} of a class wrapper (needs a cast in an array: {@code (Supplier<ClassWrapper<?>>) () -> x}).
     * Student classes are only looked up when the method is checked; if one is missing, only the parameters count
     * as missing.
     *
     * @param parentClass the class wrapper containing this method
     * @param expectedName the expected name of the method
     * @param expectedReturnType the expected return type of the method
     * @param paramTypes the expected parameter types for the method
     * @param modifiers the expected modifiers (e.g., "public", "static")
     * @throws IllegalArgumentException if a parameter type is {@code null} or of another kind
     */
    public MethodWrapper(ClassWrapper<T> parentClass, String expectedName, Class<R> expectedReturnType, Object[] paramTypes, String... modifiers) {
        this(parentClass, expectedName, TypeRef.ofNullableClass(expectedReturnType), TypeRef.ofAll(paramTypes), modifiers);
    }

    /**
     * Constructs a new MethodWrapper whose return type is a student class, e.g. {@code Drummer getDrummer()}.
     * The return type is only looked up when the method is checked; if the student class is missing, only the
     * return type counts as missing.
     *
     * @param parentClass the class wrapper containing this method
     * @param expectedName the expected name of the method
     * @param expectedReturnType the wrapper of the expected return type
     * @param paramTypes the expected parameter types, see {@link #MethodWrapper(ClassWrapper, String, Class, Object[], String...)}
     * @param modifiers the expected modifiers (e.g., "public", "static")
     */
    public MethodWrapper(ClassWrapper<T> parentClass, String expectedName, ClassWrapper<? extends R> expectedReturnType, Object[] paramTypes, String... modifiers) {
        this(parentClass, expectedName, TypeRef.ofWrapper(expectedReturnType, "the return type of " + expectedName),
                TypeRef.ofAll(paramTypes), modifiers);
    }

    /**
     * Like {@link #MethodWrapper(ClassWrapper, String, ClassWrapper, Object[], String...)} for a method with no
     * parameters.
     *
     * @param parentClass the class wrapper containing this method
     * @param expectedName the expected name of the method
     * @param expectedReturnType the wrapper of the expected return type
     * @param modifiers the expected modifiers (e.g., "public", "static")
     */
    public MethodWrapper(ClassWrapper<T> parentClass, String expectedName, ClassWrapper<? extends R> expectedReturnType, String... modifiers) {
        this(parentClass, expectedName, expectedReturnType, new Object[0], modifiers);
    }

    /**
     * Like {@link #MethodWrapper(ClassWrapper, String, ClassWrapper, Object[], String...)}, but the wrapper of the
     * return type is only taken from the supplier when the method is checked, e.g. {@code () -> TestManager.drummer}.
     *
     * @param parentClass the class wrapper containing this method
     * @param expectedName the expected name of the method
     * @param expectedReturnType supplies the wrapper of the expected return type
     * @param paramTypes the expected parameter types, see {@link #MethodWrapper(ClassWrapper, String, Class, Object[], String...)}
     * @param modifiers the expected modifiers (e.g., "public", "static")
     */
    public MethodWrapper(ClassWrapper<T> parentClass, String expectedName,
                         Supplier<? extends ClassWrapper<? extends R>> expectedReturnType, Object[] paramTypes, String... modifiers) {
        this(parentClass, expectedName, TypeRef.ofSupplier(expectedReturnType, "the return type of " + expectedName),
                TypeRef.ofAll(paramTypes), modifiers);
    }

    /**
     * Like {@link #MethodWrapper(ClassWrapper, String, Supplier, Object[], String...)} for a method with no
     * parameters.
     *
     * @param parentClass the class wrapper containing this method
     * @param expectedName the expected name of the method
     * @param expectedReturnType supplies the wrapper of the expected return type
     * @param modifiers the expected modifiers (e.g., "public", "static")
     */
    public MethodWrapper(ClassWrapper<T> parentClass, String expectedName,
                         Supplier<? extends ClassWrapper<? extends R>> expectedReturnType, String... modifiers) {
        this(parentClass, expectedName, expectedReturnType, new Object[0], modifiers);
    }

    private MethodWrapper(ClassWrapper<T> parentClass, String expectedName, TypeRef returnRef, TypeRef[] paramRefs,
                          String... modifiers) {
        super(parentClass, expectedName, modifiers);
        this.paramRefs = paramRefs;
        this.returnRef = returnRef;
        boolean fixed = Arrays.stream(paramRefs).allMatch(TypeRef::isFixed);
        this.paramTypes = fixed ? TypeRef.resolveAll(paramRefs) : null;
        this.params = new WrapperProperty<>(this.paramTypes);
        this.returnType = new WrapperProperty<>(returnRef != null && returnRef.isFixed() ? returnRef.resolve() : null);
    }

    /**
     * Constructs a new MethodWrapper for a method with no parameters.
     *
     * @param parentClass the class wrapper containing this method
     * @param expectedName the expected name of the method
     * @param expectedReturnType the expected return type of the method
     * @param modifiers the expected modifiers (e.g., "public", "static")
     */
    public MethodWrapper(ClassWrapper<T> parentClass, String expectedName, Class<R> expectedReturnType, String... modifiers) {
        this(parentClass, expectedName, expectedReturnType, new Class<?>[0], modifiers);
    }

    @Override
    public void verifyExistence(boolean throwAssertion)
    {
        super.verifyExistence(Messages.METHOD_NOT_IMPLEMENTED.format(this.expectedToString(), getParentClassWrapper().name.expected), throwAssertion);
    }

    @Override
    protected boolean legacyReportsUnexpectedStatic() {
        return true;
    }

    @Override
    protected int relevantModifierMask() {
        return Modifier.methodModifiers();
    }

    /**
     * Abstract methods of interfaces are implicitly {@code abstract}.
     */
    @Override
    protected int implicitModifiers() {
        Class<T> parent = getParentClassWrapper().getClazz();
        return super.implicitModifiers() | (parent != null && parent.isInterface() ? Modifier.ABSTRACT : 0);
    }

    /**
     * @return {@code "name(Type1,Type2)"} of the expected signature; used to keep other wrappers' members
     */
    String expectedSignatureKey() {
        return signatureKey(name.expected, getParamTypes());
    }

    /**
     * @return {@code "name(Type1,Type2)"} of the method; identifies a method within a class hierarchy
     */
    static String signatureKey(Method m) {
        return signatureKey(m.getName(), m.getParameterTypes());
    }

    /**
     * @return {@code "name(Type1,Type2)"} with the binary names of the parameter types
     */
    static String signatureKey(String name, Class<?>[] parameterTypes) {
        StringBuilder key = new StringBuilder(name).append('(');
        for (int i = 0; i < parameterTypes.length; i++) {
            if (i > 0) {
                key.append(',');
            }
            // a missing student class matches no actual method
            key.append(parameterTypes[i] == null ? "?" : parameterTypes[i].getName());
        }
        return key.append(')').toString();
    }

    @Override
    protected void findWithDeviation()
    {
        paramTypes = getParamTypes();
        params.expected = paramTypes;
        returnType.expected = getExpectedReturnType();
        Class<T> clazz = getParentClassWrapper().getClazz();
        if(clazz != null) {
            try // First try exact match
            {
                if (hasUnresolvedParameter()) {
                    throw new NoSuchMethodException(); // not with the exact types: look for the closest candidate
                }
                method = clazz.getDeclaredMethod(name.expected, paramTypes);
                name.actual = method.getName();
                name.existence = EXACT;
                params.existence = EXACT;
            } catch (NoSuchMethodException | LinkageError e) {
                findClosestCandidate(clazz);
            }
        }
        if (this.method == null)
        {
            existence = name.existence = params.existence = returnType.existence = modifiers.existence = MISSING;
        }
        else
        {
            params.actual = method.getParameterTypes();
            verifyModifiers(method.getModifiers());
            verifyType(returnType, method.getReturnType());
        }
    }

    /**
     * Finds the closest method (by Levenshtein distance, ties broken by name) with matching parameters.
     * Synthetic and bridge methods are ignored, as are methods that another wrapper of the same class
     * expects exactly (so e.g. a missing {@code getMaxSpeed()} cannot take {@code getMinSpeed()}). With an array of
     * the other element type or a more general parameter, a method is also ignored if another wrapper expects its
     * name. If none matches, a getter or setter may be taken under another common name (see
     * {@link #otherAccessor}); otherwise a method with other parameters is only remembered for the report, see
     * {@link #otherTypes}.
     */
    private void findClosestCandidate(Class<T> clazz) {
        Set<String> claimedByOthers = getParentClassWrapper().getMethodWrappers().stream()
                .filter(w -> w != this && w instanceof MethodWrapper<?, ?>)
                .map(w -> ((MethodWrapper<?, ?>) w).expectedSignatureKey())
                .collect(Collectors.toSet());
        List<Method> declared = declaredMethods(clazz);
        Method best = declared.stream()
                .filter(m -> !claimedByOthers.contains(signatureKey(m)))
                .filter(m -> parametersMatch(m.getParameterTypes()) != MISSING)
                .filter(m -> parameterDeviation(m.getParameterTypes()) < BOXED_ARRAY_SCORE || !belongsToOther(m))
                .filter(m -> isNameWithinDeviation(name.expected, m.getName(), LevenshteinSettings.getMethodNameDeviationThreshold()))
                // an array of the other element type or a more general type is only used if nothing closer exists
                .min(Comparator.<Method, Boolean>comparing(m -> parameterDeviation(m.getParameterTypes()) >= BOXED_ARRAY_SCORE)
                        .thenComparingInt(m -> levenshteinDistance(name.expected, m.getName()))
                        .thenComparingInt(m -> parameterDeviation(m.getParameterTypes()))
                        .thenComparing(Method::getName))
                .orElse(null);
        if (best == null) {
            best = otherAccessor(clazz);
            foundByOtherName = best != null;
        }
        if (best == null) {
            otherTypes = declared.stream()
                    .filter(m -> !belongsToAnotherWrapper(m))
                    // e.g. a setter is not the getter with another type
                    .filter(m -> m.getName().equals(name.expected) || m.getParameterCount() == paramTypes.length)
                    .filter(m -> isNameWithinDeviation(name.expected, m.getName(), LevenshteinSettings.getMethodNameDeviationThreshold()))
                    .min(Comparator.<Method>comparingInt(m -> levenshteinDistance(name.expected, m.getName()))
                            .thenComparingInt(m -> Math.abs(m.getParameterCount() - paramTypes.length))
                            .thenComparing(Method::getName))
                    .orElse(null);
        }
        if (best != null) {
            method = best;
            name.actual = best.getName();
            name.existence = best.getName().equals(name.expected) ? EXACT : DEVIATES;
            // a parameter whose student class is missing cannot match
            params.existence = hasUnresolvedParameter() ? MISSING : parametersMatch(best.getParameterTypes());
        }
    }

    /** @return the common names of the expected getter or setter, or an empty list if the method is neither */
    private List<String> accessorNames() {
        Matcher parts = ACCESSOR.matcher(name.expected);
        if (!parts.matches()) {
            return List.of();
        }
        String attribute = parts.group(2);
        boolean setter = parts.group(1).equals("set");
        if (paramTypes.length != (setter ? 1 : 0) || setter != (returnType.expected == void.class)) {
            return List.of();
        }
        return setter ? List.of(attribute, "set" + attribute) : List.of(attribute, "get" + attribute, "is" + attribute);
    }

    /**
     * @return the only method that is the expected getter or setter under another common name, with exactly the
     *         expected types and not belonging to another wrapper, or {@code null}, see
     *         {@link LevenshteinSettings#setGettersSettersAcceptOtherNames(boolean)}
     */
    private Method otherAccessor(Class<?> clazz) {
        if (noOtherAccessorNames || !LevenshteinSettings.isGettersSettersAcceptOtherNames()) {
            return null;
        }
        List<String> names = accessorNames();
        List<Method> candidates = declaredMethods(clazz).stream()
                .filter(m -> names.stream().anyMatch(m.getName()::equalsIgnoreCase))
                .filter(m -> Arrays.equals(paramTypes, m.getParameterTypes()) && m.getReturnType() == returnType.expected)
                .filter(m -> !fitsAnotherWrapper(m))
                .toList();
        return candidates.size() == 1 ? candidates.getFirst() : null;
    }

    /**
     * @return whether another wrapper expects a method of this name whose parameters match, and this one does not
     */
    private boolean belongsToOther(Method m) {
        return !m.getName().equals(name.expected) && getParentClassWrapper().getMethodWrappers().stream()
                .anyMatch(w -> w instanceof MethodWrapper<?, ?> other && m.getName().equals(other.name.expected)
                        && Utils.parameterDeviation(other.getParamTypes(), m.getParameterTypes()) >= 0);
    }

    /** @return the methods declared by the class without synthetic and bridge ones; empty if not loadable */
    private static List<Method> declaredMethods(Class<?> clazz) {
        try {
            return Arrays.stream(clazz.getDeclaredMethods()).filter(m -> !m.isSynthetic() && !m.isBridge()).toList();
        }
        catch (LinkageError e) {
            return List.of();
        }
    }

    /**
     * @return whether the method belongs to another method wrapper of the class: that one accepts it or expects
     *         exactly its name
     */
    private boolean fitsAnotherWrapper(Method m) {
        return getParentClassWrapper().getMethodWrappers().stream().anyMatch(w -> w != this
                && w instanceof MethodWrapper<?, ?> other && (other.name.expected.equals(m.getName()) || other.fits(m)));
    }

    /**
     * @return whether another method wrapper has the better claim on the method for the report: an exact name beats
     *         one that only fits within the threshold
     */
    private boolean belongsToAnotherWrapper(Method m) {
        if (!m.getName().equals(name.expected)) {
            return fitsAnotherWrapper(m);
        }
        return getParentClassWrapper().getMethodWrappers().stream().anyMatch(w -> w != this
                && w instanceof MethodWrapper<?, ?> other && other.name.expected.equals(name.expected) && other.fits(m));
    }

    /** @return whether name (within the threshold) and parameters of the method fit this wrapper */
    private boolean fits(Method m) {
        // getParamTypes(): may not be looked up yet
        return isNameWithinDeviation(name.expected, m.getName(), LevenshteinSettings.getMethodNameDeviationThreshold())
                && Utils.parameterDeviation(getParamTypes(), m.getParameterTypes()) >= 0;
    }

    @Override
    LevenshteinSettings.ElementKind kind() {
        return LevenshteinSettings.ElementKind.METHOD;
    }

    /**
     * The method with the closest name among those with matching parameters and return type that no other method
     * wrapper accepts: only its name is the reason why it was not found.
     */
    @Override
    String closestName() {
        Class<T> clazz = getParentClassWrapper().getClazz();
        if (clazz == null || returnType.expected == null) {
            return "";
        }
        return declaredMethods(clazz).stream()
                .filter(m -> parameterDeviation(m.getParameterTypes()) >= 0)
                .filter(m -> typeDeviation(returnType.expected, m.getReturnType()) >= 0)
                .filter(m -> !fitsAnotherWrapper(m))
                .filter(m -> isNameWithinDeviation(name.expected, m.getName(), CLOSEST_NAME_LIMIT))
                .min(Comparator.<Method>comparingInt(m -> levenshteinDistance(name.expected, m.getName()))
                        .thenComparing((Method m) -> signatureKey(m)))
                .map(m -> closestNameLine(m.getName() + "(" + typeNames(m.getParameterTypes()) + ")", m.getName(),
                        LevenshteinSettings.getMethodNameDeviationThreshold()))
                .orElse("");
    }

    private boolean hasUnresolvedParameter() {
        return Arrays.asList(paramTypes).contains(null);
    }

    /**
     * @return EXACT for identical parameter types, DEVIATES if each one matches or deviates (see
     *         {@link Utils#typeDeviation}), MISSING otherwise
     */
    private WrapperProperty.Existence parametersMatch(Class<?>[] actualParams) {
        return parameterDeviation(actualParams) < 0 ? MISSING : parameterDeviation(actualParams) == 0 ? EXACT : DEVIATES;
    }

    private int parameterDeviation(Class<?>[] actualParams) {
        return Utils.parameterDeviation(paramTypes, actualParams);
    }

    @Override
    protected void parseExistence() {
        parseExistence(name, params, returnType, modifiers);
    }

    @Override
    protected boolean foundWithOtherType() {
        return method != null ? returnType.existence == MISSING || params.existence == MISSING : otherTypes != null;
    }

    /**
     * Invokes the method on the class's default instance (or null for static methods).
     * An exception thrown by the student code fails the test with the exception type, its message and the
     * argument values.
     *
     * <p>Pass a single array argument as {@code (Object) array}: otherwise Java spreads an object array
     * (e.g. {@code String[]}) into several arguments. A wrong number of arguments is reported as
     * {@link IllegalArgumentException}.</p>
     *
     * @param params values for the method's parameters
     * @return the return value of the method, safely cast to R
     * @see #invokeWithContext(Supplier, Object...)
     */
    public R invoke(Object... params)
    {
        return invoke(null, null, params);
    }

    /**
     * Like {@link #invoke(Object...)}, but if the student code throws, the text of {@code context} is put in
     * front of the failure message, e.g. the scenario or the seed of generated inputs:
     * <pre>{@code
     * car.calculateCost().invokeWithContext(() -> "Scenario " + i + ", seed " + seed, years);
     * }</pre>
     * The supplier is only evaluated if the call fails.
     *
     * <p>Pass a single array argument as {@code (Object) array}: otherwise Java spreads an object array
     * into several arguments.</p>
     *
     * @param context supplies the text shown in front of the failure message (may be {@code null})
     * @param params values for the method's parameters
     * @return the return value of the method, safely cast to R
     */
    public R invokeWithContext(Supplier<String> context, Object... params)
    {
        return invoke(null, context, params);
    }

    /**
     * Invokes the method on a specific object instance.
     * An exception thrown by the student code fails the test with the exception type, its message and the
     * argument values; use {@link #invokeExpectingException(Class, Object, Object...)} if an exception is the
     * expected outcome.
     *
     * <p>Pass a single array argument as {@code (Object) array}: otherwise Java spreads an object array
     * (e.g. {@code String[]}) into several arguments. A wrong number of arguments is reported as
     * {@link IllegalArgumentException}.</p>
     *
     * @param obj the object to invoke the method on (null uses default instance or null for static methods)
     * @param params values for the method's parameters
     * @return the return value of the method, safely cast to R
     * @see #invokeOnSpecificObjectWithContext(Supplier, Object, Object...)
     */
    public R invokeOnSpecificObject(Object obj, Object... params)
    {
        return invoke(obj, null, params);
    }

    /**
     * Like {@link #invokeOnSpecificObject(Object, Object...)}, but if the student code throws, the text of
     * {@code context} is put in front of the failure message (e.g. the scenario or the seed of generated inputs).
     * The supplier is only evaluated if the call fails.
     *
     * <p>Pass a single array argument as {@code (Object) array}: otherwise Java spreads an object array
     * into several arguments.</p>
     *
     * @param context supplies the text shown in front of the failure message (may be {@code null})
     * @param obj the object to invoke the method on (null uses default instance or null for static methods)
     * @param params values for the method's parameters
     * @return the return value of the method, safely cast to R
     */
    public R invokeOnSpecificObjectWithContext(Supplier<String> context, Object obj, Object... params)
    {
        return invoke(obj, context, params);
    }

    @SuppressWarnings("unchecked")
    private R invoke(Object obj, Supplier<String> context, Object[] params)
    {
        verifyExistence(true);
        Object[] args;
        try {
            args = Invocations.checkArguments(valueTypes(paramTypes, method.getParameterTypes()), params, actualToString());
        }
        catch (AssertionError e) {
            throw Failure.inCall(e, callFailure(context, params));
        }
        Object[] shown = Invocations.snapshotArguments(args); // as passed, before the student code can change them
        Object val;
        try {
            val = Invocations.withArraysCopiedBack(params, args,
                    () -> Invocations.invoke(method, resolveTarget(obj), args));
        }
        catch (Throwable t) {
            if (Invocations.unwrap(t) instanceof AssertionError e) {
                throw Failure.inCall(e, callFailure(context, shown));
            }
            Invocations.rethrowIfCritical(t);
            throw callFailure(context, shown).thrown(t).error();
        }
        if (val == null || returnType.expected == null || returnType.expected == void.class) {
            return (R) val;
        }
        try {
            return (R) safeCast(val, returnType.expected, true);
        }
        catch (AssertionError e) {
            throw Failure.inCall(e, callFailure(context, shown));
        }
    }

    /**
     * @return the block of a failed call: this method, the text of the context as scenario and the arguments
     */
    private Failure callFailure(Supplier<String> context, Object[] args) {
        return Failure.of(this).scenario(Invocations.contextText(context)).arguments(args);
    }

    /**
     * Invokes the method and expects the student code to throw an exception of the given type.
     *
     * <p>Pass a single array argument as {@code (Object) array}: otherwise Java spreads an object array
     * into several arguments.</p>
     *
     * @param expected the expected exception type (subclasses are accepted). A security violation reported by
     *                 Ares, an {@link AssertionError} and an error of the virtual machine (e.g.
     *                 {@link StackOverflowError}) are only accepted if exactly that kind is expected, not for a
     *                 supertype such as {@link RuntimeException} or {@link Throwable}.
     *                 An exception of the student with a security violation of Ares among its causes is not
     *                 accepted: the violation is passed on.
     *                 The exception of a task in another thread is accepted inside its
     *                 {@link java.util.concurrent.ExecutionException} or
     *                 {@link java.util.concurrent.CompletionException}, too, and returned without that wrapper.
     * @param obj the object to invoke the method on (null uses default instance or null for static methods)
     * @param params values for the method's parameters
     * @param <X> the exception type
     * @return the thrown exception, e.g. for further assertions on its message
     */
    public <X extends Throwable> X invokeExpectingException(Class<X> expected, Object obj, Object... params) {
        verifyExistence(true);
        Object[] args = Invocations.checkArguments(valueTypes(paramTypes, method.getParameterTypes()), params, actualToString());
        Object[] shown = Invocations.snapshotArguments(args);
        Object target = resolveTarget(obj);
        Failure failure = Failure.of(this).arguments(shown)
                .expectedText(Messages.FAILURE_EXPECTED_EXCEPTION.format(expected.getSimpleName()));
        try {
            Invocations.expectingThrow(params, args, () -> Invocations.invoke(method, target, args));
            failure.actualText(Messages.NOTHING_THROWN.get());
        }
        catch (Throwable t) {
            X found = Invocations.findExpected(expected, t);
            if (found != null) {
                return found;
            }
            Invocations.rethrowIfCritical(t);
            failure.thrownInsteadOf(expected, t);
        }
        throw failure.error();
    }

    /**
     * Checks that the method and all student methods it calls contain no loop ({@code for}, {@code while},
     * {@code do-while}). Calls are followed through helpers, overriding methods, constructors, lambdas and method
     * references, also into other student classes (including classes you provide in the student sources). The
     * student's code does not run, so an endless loop fails readably. A failure names method and line of each loop.
     * The check looks only at how the code is written: always combine it with a behaviour test.
     *
     * @see ClassWrapper#assertNoLoops()
     */
    public void assertNoLoops() {
        checkCode(Messages.CODE_NO_LOOPS, false, CodeCheck::assertNoLoops);
    }

    /**
     * Like {@link #assertNoLoops()} for streams, see {@link ClassWrapper#assertNoStreams()}.
     */
    public void assertNoStreams() {
        checkCode(Messages.CODE_NO_STREAMS, false, CodeCheck::assertNoStreams);
    }

    /**
     * Checks that the method or a student method it calls uses a stream, see {@link ClassWrapper#assertNoStreams()}
     * for what counts. The student's code does not run and the check looks only at how the code is written: always
     * combine it with a behaviour test.
     */
    public void assertUsesStreams() {
        checkCode(Messages.CODE_USES_STREAMS, true, CodeCheck::assertUsesStreams);
    }

    /**
     * Checks that the method is solved recursively: it, or a student method it calls, calls itself directly or
     * through other methods, e.g. a private helper with more parameters or the next element of a list. The student's
     * code does not run and the check looks only at how the code is written: always combine it with a behaviour test.
     */
    public void assertRecursive() {
        checkCode(Messages.CODE_RECURSIVE, true, CodeCheck::assertRecursive);
    }

    /**
     * Fails with the usual message if the method is missing, and with a block if it has no code to check.
     *
     * @param expected the text of the Expected line for a method without code
     * @param required whether the check requires something, see {@link CodeCheck#ofMethod(Method, boolean)}
     * @param check the check to run
     */
    private void checkCode(Messages expected, boolean required, BiConsumer<CodeCheck, Failure> check) {
        verifyExistence(true);
        Failure failure = Failure.of(this);
        if ((method.getModifiers() & (Modifier.ABSTRACT | Modifier.NATIVE)) != 0) {
            throw failure.expectedText(expected.get())
                    .actualText(Messages.MOCK_ABSTRACT_NOT_OVERRIDDEN.format(method.getName(),
                            getParentClassWrapper().getActualName()))
                    .error();
        }
        check.accept(CodeCheck.ofMethod(method, required), failure);
    }

    /**
     * Invokes the method and passes an exception thrown by the student code on unchanged.
     * Fails with the usual message if the method is missing.
     */
    Object invokeRaw(Object obj, Object... params) throws Throwable {
        verifyExistence(true);
        return Invocations.invoke(method, resolveTarget(obj), params);
    }

    private Object resolveTarget(Object obj) {
        if (Modifier.isStatic(method.getModifiers())) {
            return null;
        }
        Object target = obj != null ? obj : getParentClassWrapper().getObj();
        if (target != null && !method.getDeclaringClass().isInstance(target)) {
            // e.g. a method of an interface on an object of a class that misses "implements"
            fail(Messages.MOCK_METHOD_NOT_IN_CLASS.format(actualToString(), getParentClassWrapper().getExpectedName(),
                    Invocations.studentClass(target.getClass()).getSimpleName()));
        }
        return target;
    }

    /**
     * Resolves student classes given as parameter types.
     *
     * @return the expected parameter types; a student class that is missing is {@code null}
     */
    public Class<?>[] getParamTypes() {
        return paramTypes != null ? paramTypes.clone() : TypeRef.resolveAll(paramRefs);
    }

    /**
     * Resolves a student class given as return type.
     *
     * @return the expected return type, or {@code null} if none was given or the student class is missing
     */
    public Class<?> getExpectedReturnType() {
        return returnRef == null ? null : returnRef.resolve();
    }

    /**
     * @return the parameter types of the student's method, or the expected ones if the method is missing
     */
    public Class<?>[] getActualParamTypes() {
        ensureChecked();
        return method == null ? paramTypes.clone() : method.getParameterTypes();
    }

    /**
     * @return a wrapper of the same getter (no parameters) or setter (one parameter) that expects another type as
     *         return type or parameter; this wrapper and its verdict stay as they are
     */
    MethodWrapper<T, ?> expecting(Class<?> otherType) {
        TypeRef other = TypeRef.ofNullableClass(otherType);
        boolean getter = paramRefs.length == 0;
        MethodWrapper<T, ?> substitute = new MethodWrapper<>(getParentClassWrapper(), name.expected,
                getter ? other : returnRef, getter ? paramRefs : new TypeRef[] {other}, expectedModifiers());
        substitute.noOtherAccessorNames = true;
        return substitute;
    }

    /**
     * @return the return type of the student's method, or {@code null} if the method is missing
     */
    Class<?> actualReturnType() {
        ensureChecked();
        return method == null ? null : method.getReturnType();
    }

    /**
     * @return the student's method, or {@code null} if it is missing
     */
    Method actualMethod() {
        ensureChecked();
        return method;
    }

    private static String typeNames(Class<?>[] types) {
        return Arrays.stream(types).map(Class::getSimpleName).collect(Collectors.joining(", "));
    }

    /**
     * @return the name and parameter types of the student's method (the expected ones if it is missing), e.g.
     *         {@code calculateLoudness(double, double)}, for the Method line of a {@link Failure}
     */
    String signature() {
        ensureChecked();
        if (method == null) {
            return name.expected + "(" + TypeRef.simpleNames(paramRefs) + ")";
        }
        return method.getName() + "(" + Failure.simpleNames(method.getParameterTypes()) + ")";
    }

    @Override
    public String expectedToString()
    {
        return String.format(
                "%s %s %s(%s)",
                modifiers.expected,
                returnRef == null ? "<missing>" : returnRef.expectedSimpleName(),
                name.expected,
                TypeRef.simpleNames(paramRefs)
        ).trim();
    }

    @Override
    public String actualToString() {
        Method shown = method != null ? method : otherTypes;
        if(shown == null) {
            return "<missing>";
        }
        return String.format(
                "%s %s %s(%s)",
                method != null ? modifiers.actual : Modifier.toString(shown.getModifiers() & relevantModifierMask()),
                shown.getReturnType().getSimpleName(),
                shown.getName(),
                typeNames(shown.getParameterTypes())
        ).trim();
    }
}
