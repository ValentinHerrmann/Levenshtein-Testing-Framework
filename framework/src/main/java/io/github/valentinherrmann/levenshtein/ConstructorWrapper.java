package io.github.valentinherrmann.levenshtein;


import org.assertj.core.api.Assertions;

import static io.github.valentinherrmann.levenshtein.WrapperProperty.Existence.*;

import java.lang.classfile.ClassModel;
import java.lang.classfile.MethodModel;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

/**
 * Wrapper for class constructors that verifies their existence, parameter types, and modifiers.
 * Provides methods to invoke constructors and create instances.
 *
 * @param <T> the type of the class whose constructor is being wrapped
 */
public class ConstructorWrapper<T> extends Wrapper<T>
{
    /**
     * The expected parameter types as specified; student classes are only resolved when the constructor is checked.
     */
    private final TypeRef[] paramRefs;

    /**
     * The resolved expected parameter types; a missing student class is {@code null}. Set when the constructor is
     * checked (immediately if all types are fixed classes).
     */
    private Class<?>[] paramTypes;

    /**
     * Expected and actual parameter types and their existence (EXACT, DEVIATES for primitive/wrapper
     * differences, MISSING).
     */
    private final WrapperProperty<Class<?>[]> params;

    /**
     * The actual constructor found via reflection.
     */
    Constructor<T> constructor;

    /**
     * The enclosing class if the found constructor belongs to an inner (non-static nested) class and therefore
     * takes the outer instance as hidden first parameter that the test does not pass; otherwise null.
     */
    private Class<?> outerType;

    /**
     * A constructor with as many parameters as expected but other types, if {@link #constructor} is missing:
     * only shown in {@link #toString()}, never used.
     */
    private Constructor<?> otherTypes;

    /** The latest failure because the constructor is missing. */
    private AssertionError notImplemented;

    /**
     * Constructs a new ConstructorWrapper for verifying a class constructor.
     *
     * @param parentClass the class wrapper containing this constructor
     * @param paramTypes the expected parameter types for the constructor
     * @param modifiers the expected modifiers (e.g., "public", "protected")
     */
    public ConstructorWrapper(ClassWrapper<T> parentClass, Class<?>[] paramTypes, String... modifiers) {
        this(parentClass, TypeRef.ofAll(paramTypes), modifiers);
    }

    /**
     * Constructs a new ConstructorWrapper whose parameter types may include student classes. Each parameter type
     * is a {@link Class}, a {@link ClassWrapper} (e.g. {@code ClassWrapper.reference("Guitarist", "band")}) or a
     * {@link java.util.function.Supplier} of a class wrapper (needs a cast in an array:
     * {@code (Supplier<ClassWrapper<?>>) () -> x}). Student classes are only looked up when the constructor is
     * checked; if one is missing, only the parameters count as missing.
     *
     * @param parentClass the class wrapper containing this constructor
     * @param paramTypes the expected parameter types for the constructor
     * @param modifiers the expected modifiers (e.g., "public", "protected")
     * @throws IllegalArgumentException if a parameter type is {@code null} or of another kind
     */
    public ConstructorWrapper(ClassWrapper<T> parentClass, Object[] paramTypes, String... modifiers) {
        this(parentClass, TypeRef.ofAll(paramTypes), modifiers);
    }

    private ConstructorWrapper(ClassWrapper<T> parentClass, TypeRef[] paramRefs, String... modifiers) {
        super(parentClass, "", modifiers);
        this.paramRefs = paramRefs;
        boolean fixed = Arrays.stream(paramRefs).allMatch(TypeRef::isFixed);
        this.paramTypes = fixed ? TypeRef.resolveAll(paramRefs) : null;
        this.params = new WrapperProperty<>(this.paramTypes);
    }

    /**
     * Constructs a new ConstructorWrapper for a no-argument constructor.
     *
     * @param parentClass the class wrapper containing this constructor
     * @param modifiers the expected modifiers (e.g., "public")
     */
    public ConstructorWrapper(ClassWrapper<T> parentClass, String modifiers) {
        this(parentClass, new Class<?>[] {}, modifiers);
    }

    @Override
    public void verifyExistence(boolean throwAssertion) {
        try {
            super.verifyExistence(Messages.CONSTRUCTOR_NOT_IMPLEMENTED.format(
                    this.expectedToString(), getParentClassWrapper().name.expected), throwAssertion);
        }
        catch (AssertionError e) {
            notImplemented = e;
            throw e;
        }
    }

    /**
     * @return whether the error is the latest "not implemented" failure of this constructor
     */
    boolean hasThrown(AssertionError error) {
        return notImplemented == error;
    }

    /**
     * Looks up the declared constructor (any visibility). If no constructor with exactly the expected parameter
     * types exists, the closest constructor whose parameter types deviate (see {@link Utils#typeDeviation}) is used.
     */
    @Override
    @SuppressWarnings("unchecked")
    protected void findWithDeviation()
    {
        paramTypes = getParamTypes();
        params.expected = paramTypes;
        boolean unresolved = Arrays.asList(paramTypes).contains(null);
        Class<T> clazz = getParentClassWrapper().getClazz();
        if(clazz != null) {
            try {
                if (unresolved) {
                    throw new NoSuchMethodException(); // not with the exact types: look for the closest candidate
                }
                constructor = clazz.getDeclaredConstructor(paramTypes);
                params.existence = EXACT;
            }
            catch (NoSuchMethodException | LinkageError e) {
                try {
                    int bestScore = Integer.MAX_VALUE;
                    for (Constructor<?> candidate : clazz.getDeclaredConstructors()) {
                        int score = candidate.isSynthetic() || takesOuterInsteadOfFirst(candidate) ? -1
                                : parameterDeviation(candidate.getParameterTypes());
                        if (score >= 0 && score < bestScore) {
                            bestScore = score;
                            constructor = (Constructor<T>) candidate;
                            // a parameter whose student class is missing cannot match
                            params.existence = unresolved ? MISSING : DEVIATES;
                        }
                    }
                }
                catch (LinkageError ignored) {
                    // treated as missing
                }
            }
            if (constructor == null && isInnerClass(clazz)) {
                findWithOuterInstance(clazz);
            }
        }
        if(constructor != null) {
            params.actual = visibleParamTypes();
            verifyModifiers(constructor.getModifiers());
        }
        else {
            existence = params.existence = modifiers.existence = MISSING;
            otherTypes = clazz == null ? null : otherTypesCandidate(clazz);
        }
    }

    /**
     * @return whether the class is an inner class, whose constructors take the outer instance as first parameter
     */
    static boolean isInnerClass(Class<?> c) {
        return c.isMemberClass() && !Modifier.isStatic(c.getModifiers()) && !c.isInterface();
    }

    /**
     * @return whether the first parameter is the hidden outer instance although the test expects another type there
     *         (which could be a subclass of the outer class)
     */
    private boolean takesOuterInsteadOfFirst(Constructor<?> candidate) {
        return isInnerClass(candidate.getDeclaringClass()) && paramTypes.length > 0
                && paramTypes[0] != candidate.getParameterTypes()[0];
    }

    /**
     * Looks for a constructor of an inner class that takes the outer instance and then the expected parameters,
     * e.g. if the test expects a {@code static} nested class but the student left out {@code static}. The class
     * wrapper reports the missing {@code static}; the constructor itself does not deviate because of it and is
     * invoked with a default object of the outer class.
     */
    @SuppressWarnings("unchecked")
    private void findWithOuterInstance(Class<T> clazz) {
        Class<?> outer = clazz.getEnclosingClass();
        int bestScore = Integer.MAX_VALUE;
        try {
            for (Constructor<?> candidate : clazz.getDeclaredConstructors()) {
                Class<?>[] types = candidate.getParameterTypes();
                if (candidate.isSynthetic() || types.length != paramTypes.length + 1 || types[0] != outer) {
                    continue;
                }
                int score = parameterDeviation(Arrays.copyOfRange(types, 1, types.length));
                if (score >= 0 && score < bestScore) {
                    bestScore = score;
                    constructor = (Constructor<T>) candidate;
                    // a parameter whose student class is missing cannot match
                    params.existence = Arrays.asList(paramTypes).contains(null) ? MISSING : score == 0 ? EXACT : DEVIATES;
                }
            }
        }
        catch (LinkageError ignored) {
            // treated as missing
        }
        if (constructor != null) {
            outerType = outer;
        }
    }

    /**
     * @return the parameter types the test passes: those of the found constructor without a hidden outer
     *         instance, or the expected ones if the constructor is missing
     */
    private Class<?>[] visibleParamTypes() {
        if (constructor == null) {
            return paramTypes.clone();
        }
        Class<?>[] all = constructor.getParameterTypes();
        return outerType == null ? all : Arrays.copyOfRange(all, 1, all.length);
    }

    /**
     * @return all parameter types of the found constructor, including a hidden outer instance
     */
    Class<?>[] fullParamTypes() {
        return constructor.getParameterTypes();
    }

    /**
     * Prepends the shared object of the outer class ({@link ClassWrapper#outerObj()}) if the constructor belongs
     * to an inner class.
     *
     * @param args the (checked) arguments passed by the test
     * @return the arguments for the actual constructor
     */
    Object[] withOuterInstance(Object[] args) {
        if (outerType == null) {
            return args;
        }
        Object[] all = new Object[args.length + 1];
        all[0] = getParentClassWrapper().outerObj();
        System.arraycopy(args, 0, all, 1, args.length);
        return all;
    }

    private int parameterDeviation(Class<?>[] actual) {
        return Utils.parameterDeviation(paramTypes, actual);
    }

    /**
     * @return the types the arguments of the test are converted to, see {@link Utils#valueType(Class, Class)}
     */
    Class<?>[] valueTypes() {
        return Utils.valueTypes(paramTypes, visibleParamTypes());
    }

    /**
     * Invokes the constructor with the specified arguments to create a new instance.
     * For abstract classes, uses ByteBuddy to create a dynamic subclass instance.
     * An exception thrown by the student code fails the test with the exception type, its message and the
     * argument values; use {@link #invokeExpectingException(Class, Object...)} if an exception is the expected
     * outcome.
     *
     * <p>Pass a single array argument as {@code (Object) array}: otherwise Java spreads an object array
     * (e.g. {@code String[]}) into several arguments. A wrong number of arguments is reported as
     * {@link IllegalArgumentException}.</p>
     *
     * @param args the arguments to pass to the constructor
     * @return a new instance of the class
     */
    @SuppressWarnings("unchecked")
    public T invoke(Object... args)
    {
        verifyExistence(true);
        if (isParentAbstract()) {
            return (T) getParentClassWrapper().getDynamicSubclassObj(this, args);
        }
        Object[] checked;
        try {
            checked = Invocations.checkArguments(valueTypes(), args, actualToString());
        }
        catch (AssertionError e) {
            throw Failure.inCall(e, Failure.of(this).arguments(args));
        }
        Object[] shown = Invocations.snapshotArguments(checked); // as passed, before the student code can change them
        try {
            return (T) Invocations.withArraysCopiedBack(args, checked,
                    () -> Invocations.newInstance(constructor, withOuterInstance(checked)));
        }
        catch (Throwable t) {
            if (Invocations.unwrap(t) instanceof AssertionError e) {
                throw Failure.inCall(e, Failure.of(this).arguments(shown));
            }
            Invocations.rethrowIfCritical(t);
            throw Failure.of(this).arguments(shown).thrown(t).error();
        }
    }

    /**
     * Invokes the constructor and expects the student code to throw an exception of the given type.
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
     * @param args the arguments to pass to the constructor
     * @param <X> the exception type
     * @return the thrown exception, e.g. for further assertions on its message
     */
    public <X extends Throwable> X invokeExpectingException(Class<X> expected, Object... args) {
        verifyExistence(true);
        Object[] checked = Invocations.checkArguments(valueTypes(), args, actualToString());
        Object[] shown = Invocations.snapshotArguments(checked);
        boolean dynamic = isParentAbstract();
        // abstract classes: the generated subclass calls the student's constructor, whose exception is not wrapped
        Constructor<?> target = constructor;
        if (dynamic) {
            try {
                target = getParentClassWrapper().dynamicSubclassConstructor(constructor.getParameterTypes());
            }
            catch (AssertionError failure) {
                // generating the subclass failed: show the arguments, as getDynamicSubclassObj does
                throw Failure.inCall(failure, Failure.of(this).arguments(shown));
            }
        }
        Failure failure = Failure.of(this).arguments(shown)
                .expectedText(Messages.FAILURE_EXPECTED_EXCEPTION.format(expected.getSimpleName()));
        try {
            Constructor<?> called = target;
            Invocations.expectingThrow(args, checked,
                    () -> Invocations.newInstance(called, withOuterInstance(checked)));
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
     * Checks that the constructor passes the given parameters unchanged to the constructor of the superclass, e.g.
     * {@code super(name, year)}. The check reads the compiled code: no student code runs, so a mistake in the
     * superclass constructor does not fail it. It looks only at how the code is written: always combine it with a
     * behaviour test.
     *
     * <p>Unchanged means the value of the parameter itself, also through a local variable, {@code this(...)}, a cast
     * to a more general type, boxing, an implicit conversion such as {@code int} to {@code double}, or
     * {@link java.util.Objects#requireNonNull(Object)}. Checks before {@code super(...)} are allowed. For solutions
     * that may convert or copy the value first, use {@link #assertPassesDerivedToSuper(int...)}.</p>
     *
     * <p>Parameters of the same type must be passed in the given order. Other arguments of {@code super(...)}, e.g.
     * constants, are not checked. Name a parameter twice if it is passed twice: {@code assertPassesToSuper(0, 0)}
     * for {@code super(side, side)}.</p>
     *
     * @param paramIndices the positions of the parameters in this wrapper's parameter types, starting at 0
     * @throws IllegalArgumentException if no position is given or this constructor has no such parameter
     */
    public void assertPassesToSuper(int... paramIndices) {
        assertPassesToSuper(false, paramIndices);
    }

    /**
     * Like {@link #assertPassesToSuper(int...)}, but also accepts an argument that is computed from the parameter,
     * e.g. {@code super(values.clone())}, {@code super(name.trim())} or {@code super(Math.max(0, price))}.
     *
     * <p>An argument list of constants and other parameters fails. How a value is computed, the order of computed
     * arguments, and which of the parameters used before {@code super(...)} a computed argument comes from are not
     * checked: always combine it with a behaviour test.</p>
     *
     * @param paramIndices the positions of the parameters in this wrapper's parameter types, starting at 0
     * @throws IllegalArgumentException if no position is given or this constructor has no such parameter
     */
    public void assertPassesDerivedToSuper(int... paramIndices) {
        assertPassesToSuper(true, paramIndices);
    }

    private void assertPassesToSuper(boolean derived, int[] paramIndices) {
        if (paramIndices.length == 0) {
            throw new IllegalArgumentException("Name at least one parameter that is passed to super(...)");
        }
        for (int index : paramIndices) {
            if (index < 0 || index >= paramRefs.length) {
                throw new IllegalArgumentException("There is no parameter " + index + " in the expected constructor "
                        + expectedToString() + "; positions start at 0");
            }
        }
        verifyExistence(true);
        Class<T> clazz = getParentClassWrapper().getClazz();
        StudentCode classes = StudentCode.of(clazz);
        ClassModel owner = classes.model(clazz);
        MethodModel code = StudentCode.method(owner, "<init>", StudentCode.descriptor(constructor));
        SuperCall call = SuperCall.of(classes, owner, code);

        int hidden = outerType == null ? 0 : 1; // the object of the outer class is the first parameter then
        int[] positions = Arrays.stream(paramIndices).map(i -> i + hidden).toArray();
        if (!call.passes(derived, positions)) {
            IntFunction<String> names = i -> i < hidden ? null : SuperCall.parameterName(code, i, hidden);
            Messages expected = derived ? Messages.SUPER_DERIVED : Messages.SUPER_UNCHANGED;
            throw Failure.of(this)
                    .expectedText(expected.format(
                            Arrays.stream(positions).mapToObj(names).collect(Collectors.joining(", "))))
                    .actualText(CodeCheck.place(call.describe(names), call.line())).error();
        }
    }

    private boolean isParentAbstract() {
        Class<T> parent = getParentClassWrapper().getClazz();
        return Modifier.isAbstract(parent.getModifiers()) || parent.isInterface();
    }

    @Override
    LevenshteinSettings.ElementKind kind() {
        return LevenshteinSettings.ElementKind.CONSTRUCTOR;
    }

    @Override
    protected int relevantModifierMask() {
        return Modifier.constructorModifiers();
    }

    @Override
    protected void parseExistence() {
        parseExistence(params, modifiers);
    }

    @Override
    protected boolean foundWithOtherType() {
        return constructor == null && otherTypes != null;
    }

    /**
     * Whether the constructor is only missing because the student uses another type for an attribute.
     *
     * @param expected the expected type of the attribute
     * @param student the student's type of the attribute
     * @return whether a constructor would match if {@code student} were accepted for {@code expected}
     */
    boolean missingOnlyBecauseOf(Class<?> expected, Class<?> student) {
        ensureChecked();
        if (!foundWithOtherType()) {
            return false;
        }
        Class<?>[] actual = otherTypes.getParameterTypes();
        for (int i = 0; i < actual.length; i++) {
            boolean replaced = paramTypes[i] == expected && actual[i] == student;
            if (!replaced && (paramTypes[i] == null || Utils.typeDeviation(paramTypes[i], actual[i]) < 0)) {
                return false;
            }
        }
        return true;
    }

    /**
     * @return the constructor with as many parameters as expected and the fewest other types, or null
     */
    private Constructor<?> otherTypesCandidate(Class<T> clazz) {
        Constructor<?> best = null;
        int bestDiffering = Integer.MAX_VALUE;
        try {
            for (Constructor<?> candidate : clazz.getDeclaredConstructors()) {
                Class<?>[] types = candidate.getParameterTypes();
                if (candidate.isSynthetic() || types.length != paramTypes.length) {
                    continue;
                }
                int differing = 0;
                for (int i = 0; i < types.length; i++) {
                    differing += types[i].equals(paramTypes[i]) ? 0 : 1;
                }
                if (differing < bestDiffering) {
                    best = candidate;
                    bestDiffering = differing;
                }
            }
        }
        catch (LinkageError ignored) {
            // treated as missing
        }
        return best;
    }

    private static String typeNames(Class<?>[] types) {
        return Arrays.stream(types).map(Class::getSimpleName).collect(Collectors.joining(", "));
    }

    /**
     * @return the class name and parameter types of the student's constructor (the expected ones if it is missing),
     *         e.g. {@code Car(String, int)}, for the Method line of a {@link Failure}
     */
    String signature() {
        ensureChecked();
        String actualName = getParentClassWrapper().name.actual;
        if (constructor == null || actualName == null) {
            return getParentClassWrapper().name.expected + "(" + TypeRef.simpleNames(paramRefs) + ")";
        }
        return actualName + "(" + Failure.simpleNames(visibleParamTypes()) + ")";
    }

    @Override
    public String expectedToString() {
        return String.format(
                "%s %s(%s)",
                modifiers.expected,
                getParentClassWrapper().name.expected,
                TypeRef.simpleNames(paramRefs)
        ).trim();
    }

    @Override
    public String actualToString() {
        ensureChecked();
        Constructor<?> shown = constructor != null ? constructor : otherTypes;
        if(shown == null) {
            return "<missing>";
        }
        return String.format(
                "%s %s(%s)",
                constructor != null ? modifiers.actual : Modifier.toString(shown.getModifiers() & relevantModifierMask()),
                getParentClassWrapper().name.actual,
                typeNames(shown.getParameterTypes())
        ).trim();
    }

    /**
     * Retrieves the parameter types expected for this constructor, resolving student classes given as types.
     *
     * @return an array of parameter types; a student class that is missing is {@code null}
     */
    public Class<?>[] getParamTypes() {
        return paramTypes != null ? paramTypes.clone() : TypeRef.resolveAll(paramRefs);
    }

    /**
     * Retrieves the parameter types of the constructor actually found (they may deviate from the expected ones,
     * e.g. {@code Integer} for {@code int} or {@code Boolean[]} for {@code boolean[]}).
     *
     * @return the actual parameter types, or the expected ones if the constructor is missing
     */
    public Class<?>[] getActualParamTypes() {
        ensureChecked();
        return visibleParamTypes();
    }
}
