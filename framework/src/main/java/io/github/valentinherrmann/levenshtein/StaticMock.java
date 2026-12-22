package io.github.valentinherrmann.levenshtein;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.fail;

/**
 * Replaces static methods of a student class with test code and records every call, until it is closed or its test
 * ends. Created with {@link ClassWrapper#mockStatic()}; the counterpart of {@link Mock} for utility classes.
 *
 * <pre>{@code
 * StaticMock<?> tools = toolsWrapper.mockStatic()
 *         .override(toolsWrapper.normalise, args -> "x");
 * assertThat(toolsWrapper.normaliseAll.invoke(List.of("a", "b"))).isEqualTo(List.of("x", "x"));
 * tools.assertCalled(toolsWrapper.normalise, 2);
 * }</pre>
 *
 * <ul>
 *   <li>An overridden method runs the test's function. Every other method runs the student's code (supervised by
 *       Ares as usual), or returns its default value after {@link #othersReturnDefaults()}.</li>
 *   <li>Calls are seen in the called method itself, so it does not matter who calls it: other student classes,
 *       method references, lambdas, other threads or the test. {@code private} methods and {@code final} classes,
 *       interfaces, enums and records work, too. Every call of a recursive method counts.</li>
 *   <li>Methods are matched by the method the wrapper <b>actually found</b>. If the student left out
 *       {@code static}, the method is replaced and recorded for all objects of the class.</li>
 *   <li>Only methods that the class itself declares: for an inherited static method, mock the superclass.</li>
 *   <li>While a function of the test runs, calls from its thread run the student's code and are not recorded, so a
 *       function may call the original method.</li>
 *   <li>The {@code values()} and {@code valueOf(String)} of an enum are neither replaced nor recorded.</li>
 *   <li>A call that a static initialiser makes, directly or through other methods, runs the student's code and is not
 *       recorded, so static attributes keep the values of the student's code. This does not hold for a class that is
 *       first used after {@value Mock#MAX_RECORDED_CALLS} recorded calls of the same method, or whose initialiser
 *       computes in another thread or in a recursion of about 500 levels. The mocked class is initialised before the
 *       mock starts.</li>
 *   <li>A class has one static mock at a time: another {@code mockStatic()} ends the first one. Start it in the test
 *       or in {@code @BeforeEach}: {@link StaticStateReset} ends all static mocks after each test. Without
 *       {@link LevenshteinTest}, use try-with-resources.</li>
 * </ul>
 *
 * @param <T> the type of the mocked class
 */
public final class StaticMock<T> implements AutoCloseable {

    /** The running static mock of each class. */
    private static final Map<Class<?>, StaticMock<?>> ACTIVE = new ConcurrentHashMap<>();

    /** Tells {@link StaticMockDispatch#exit} to return the default value. */
    private static final Object[] DEFAULT_VALUE = {};

    /** How far the calls are searched for a static initialiser; a limit, because a recursion can be very deep. */
    private static final int SEARCHED_FRAMES = 500;

    /** CLOSED: the calls can still be checked. EXPIRED: ended by the reset before a later test. */
    private enum Phase { ACTIVE, CLOSED, EXPIRED }

    private final Class<T> mocked;
    private final StaticMockTransformer transformer;
    private final MockState state = new MockState();
    /** Set while a function of an override runs in the thread. */
    private final ThreadLocal<Boolean> inFunction = new ThreadLocal<>();
    private volatile boolean othersReturnDefaults;
    private volatile Phase phase = Phase.ACTIVE;

    StaticMock(ClassWrapper<T> classWrapper) {
        this(classWrapper, StaticMockTransformer::instrumentation);
    }

    StaticMock(ClassWrapper<T> classWrapper, Supplier<Instrumentation> instrumentation) {
        classWrapper.verifyExistence(true);
        this.mocked = classWrapper.getClazz();
        requireStudentClass();
        initialise(classWrapper);
        StaticMock<?> previous = ACTIVE.get(mocked);
        if (previous != null) {
            previous.close();
        }
        this.transformer = StaticMockTransformer.install(mocked, instrumentation.get());
        ACTIVE.put(mocked, this);
    }

    /** The code put into the class must find the framework: impossible e.g. in classes of the JDK. */
    private void requireStudentClass() {
        try {
            if (Class.forName(StaticMockDispatch.class.getName(), false, mocked.getClassLoader())
                    == StaticMockDispatch.class) {
                return;
            }
        }
        catch (ClassNotFoundException e) {
            // reported below
        }
        throw new IllegalArgumentException("mockStatic() only works for classes of the student code, not for "
                + mocked.getName() + ".");
    }

    /** A static attribute must not keep a value that came from an override. */
    private void initialise(ClassWrapper<T> classWrapper) {
        Throwable t = Invocations.initialisationFailure(mocked);
        if (t != null) {
            Invocations.rethrowIfCritical(t);
            fail(Messages.CLASS_INITIALIZATION_FAILED.format(classWrapper.getExpectedName(), Invocations.describe(t)));
        }
    }

    /**
     * Replaces a method: every call of it runs {@code function} instead of the student's code. Arguments, result and
     * exceptions are treated as in {@link Mock#override(MethodWrapper, Function)}.
     *
     * @param method a method that the mocked class declares; it may be {@code private}
     * @param function computes the return value from the arguments
     * @return this mock
     */
    public StaticMock<T> override(MethodWrapper<?, ?> method, Function<Object[], Object> function) {
        Objects.requireNonNull(function, "function");
        requirePhase(phase == Phase.ACTIVE);
        state.override(checkedKey(method), method, function);
        return this;
    }

    /**
     * Replaces a method by one that always returns {@code value}.
     *
     * @param method a method that the mocked class declares
     * @param value the value to return (converted like the result of {@link #override(MethodWrapper, Function)})
     * @return this mock
     */
    public StaticMock<T> returning(MethodWrapper<?, ?> method, Object value) {
        return override(method, args -> value);
    }

    /**
     * Makes all static methods without override return their default value ({@code 0}, {@code false}, {@code null})
     * instead of running the student's code, also the method under test if it is in this class. Their calls are still
     * recorded.
     *
     * @return this mock
     */
    public StaticMock<T> othersReturnDefaults() {
        requirePhase(phase == Phase.ACTIVE);
        othersReturnDefaults = true;
        return this;
    }

    /**
     * How often a method was called since {@link ClassWrapper#mockStatic()}, by student code or by the test.
     *
     * @param method a method that the mocked class declares
     * @return the number of calls
     */
    public long callCount(MethodWrapper<?, ?> method) {
        return state.callCount(checkedKey(method));
    }

    /**
     * The arguments of the recorded calls: the first {@value Mock#MAX_RECORDED_CALLS} calls, in call order (calls from
     * several threads in the order they were recorded). Same values as {@link Mock#calls(MethodWrapper)}.
     *
     * @param method a method that the mocked class declares
     * @return the arguments of each call
     */
    public List<Object[]> calls(MethodWrapper<?, ?> method) {
        return state.calls(checkedKey(method), method);
    }

    /**
     * Fails unless the method was called exactly {@code times} times. The message shows the arguments of the recorded
     * calls.
     *
     * @param method a method that the mocked class declares
     * @param times the expected number of calls
     */
    public void assertCalled(MethodWrapper<?, ?> method, int times) {
        assertCalled(method, times, null);
    }

    /**
     * Like {@link #assertCalled(MethodWrapper, int)}, but the text of {@code context} is put in front of the failure
     * message.
     *
     * @param method a method that the mocked class declares
     * @param times the expected number of calls
     * @param context supplies the text shown in front of the failure message (may be {@code null})
     */
    public void assertCalled(MethodWrapper<?, ?> method, int times, Supplier<String> context) {
        state.assertCalled(checkedKey(method), method, times, context);
    }

    /**
     * Fails if the method was called.
     *
     * @param method a method that the mocked class declares
     */
    public void assertNotCalled(MethodWrapper<?, ?> method) {
        assertCalled(method, 0, null);
    }

    /**
     * Forgets all recorded calls, e.g. after preparing the test.
     */
    public void resetCalls() {
        state.resetCalls();
    }

    /**
     * Gives the class its own methods back. The recorded calls can still be checked; overrides can no longer be
     * added. Closing twice does nothing.
     */
    @Override
    public void close() {
        end(Phase.CLOSED);
    }

    /** Ends all static mocks, see {@link StaticStateReset}. */
    static void endAll() {
        RuntimeException failure = null;
        for (StaticMock<?> mock : ACTIVE.values()) {
            try {
                mock.end(Phase.EXPIRED);
            }
            catch (RuntimeException e) {
                // the other mocks must end, too
                failure = failure == null ? e : failure;
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    private void end(Phase next) {
        if (ACTIVE.remove(mocked, this)) {
            phase = next;
            transformer.uninstall();
        }
    }

    /** Checks that calls of the method can be seen (otherwise they could neither be replaced nor recorded). */
    private String checkedKey(MethodWrapper<?, ?> method) {
        requirePhase(phase != Phase.EXPIRED);
        method.verifyExistence(true);
        Method actual = method.actualMethod();
        if (StaticMockTransformer.isGeneratedEnumMethod(actual)) {
            throw new IllegalArgumentException(method.actualToString() + " of " + mocked.getName()
                    + " is generated by the compiler: a static mock can neither replace nor record it.");
        }
        if (actual.getDeclaringClass() != mocked) {
            throw new IllegalArgumentException(method.actualToString() + " is declared in "
                    + actual.getDeclaringClass().getName() + ", not in " + mocked.getName()
                    + ": call mockStatic() on the wrapper of the class that declares the method.");
        }
        return MethodWrapper.signatureKey(actual);
    }

    private void requirePhase(boolean usable) {
        if (!usable) {
            throw new IllegalStateException("The static mock of " + mocked.getName() + " has ended (close(), another"
                    + " mockStatic() of the class, or the end of its test). Call mockStatic() in the test or in @BeforeEach.");
        }
    }

    /** @see StaticMockDispatch#enter */
    static Object[] intercept(Class<?> type, String key, Object self, Object[] args) throws Throwable {
        StaticMock<?> mock = ACTIVE.get(type);
        return mock == null || mock.inFunction.get() != null ? null : mock.handle(key, self, args);
    }

    /** @return whether a static initialiser is among the nearest {@link #SEARCHED_FRAMES} calls */
    private static boolean calledByStaticInitialiser() {
        return StackWalker.getInstance().walk(frames -> frames.limit(SEARCHED_FRAMES)
                .anyMatch(frame -> frame.getMethodName().equals("<clinit>")));
    }

    private Object[] handle(String key, Object self, Object[] args) throws Throwable {
        // A value that a static initialiser computes stays for the rest of the test JVM, so it must be the student's
        // own. The stack is only searched while calls are still kept: searching it for every call of a long loop would
        // take too long.
        if (state.callCount(key) < Mock.MAX_RECORDED_CALLS && calledByStaticInitialiser()) {
            return null;
        }
        state.record(key, args);
        MockState.Replacement replacement = state.override(key);
        if (replacement == null) {
            return othersReturnDefaults && self == null ? DEFAULT_VALUE : null;
        }
        inFunction.set(true);
        try {
            return new Object[] {replacement.apply(replacement.wrapper().actualMethod().getReturnType(), args)};
        }
        finally {
            inFunction.remove();
        }
    }
}
