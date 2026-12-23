package io.github.valentinherrmann.levenshtein;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.junit.jupiter.api.DynamicTest;
import org.opentest4j.AssertionFailedError;

/**
 * The one format of every behaviour failure: a block of labelled lines, localized with {@link Messages} and
 * {@link LevenshteinSettings#getLanguage()}. The framework reports exceptions of student code,
 * {@code invokeExpectingException} and {@code testGettersSetters} with it, and test authors use it for their
 * own checks, so students see the same format everywhere:
 * <pre>
 * Method:   calculateLoudness(double, double)
 * Scenario: generated case 3, seed 2040003
 * Input:    volume = 12.50, crowdNoise = 3.00
 * Expected: 31.25
 * Actual:   27.00
 * </pre>
 * <pre>{@code
 * throw Failure.of(methodWrapper)
 *         .scenario("generated case 3, seed 2040003")
 *         .input("volume = 12.50, crowdNoise = 3.00")
 *         .expected(31.25).actual(actual)
 *         .error();
 * }</pre>
 * Lines that are not set are left out. The {@link AssertionError} of {@link #error()} never has a cause, so no
 * stack trace of the student code is shown.
 *
 * <p>To check many cases and report one of them, use {@link #forEachCase(Iterable, Consumer)}. It shows the first
 * block built from a {@link StackOverflowError} or {@link OutOfMemoryError} if there is one (see
 * {@link #isResourceError(Throwable)}), otherwise the first failure, plus the number of failed cases:</p>
 * <pre>{@code
 * Failure.forEachCase(List.of(1, 2, 3), n ->
 *         assertEquals(n * n, square.invoke(n)));
 * }</pre>
 *
 * <p>Structural failures (a missing class, method, ...) keep their short form and do not use this block.</p>
 */
public final class Failure {

    /**
     * The blocks created by {@link #error()}, by the identity of the error ({@link Throwable} does not override
     * {@code equals}). The error itself must stay exactly an {@link AssertionError}: Ares reports any other class
     * of throwable as an unexpected error with its class name in front of the message.
     */
    private static final Map<AssertionError, Failure> BLOCKS = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * The test source of the {@link DynamicTest}s of {@link #caseGroupTestFactory(String, Consumer, CaseGroup[])}.
     * Without one, JUnit uses the factory method as their source, and Surefire then reports them by position
     * ({@code chooseProp()[1]}) instead of by name, so Artemis would mix up the groups when one is added.
     */
    private static final URI CASE_GROUP_SOURCE = URI.create("levenshtein:case-group");

    private final String member;
    /**
     * The label of the member line: {@link Messages#FAILURE_METHOD}, {@link Messages#FAILURE_CONSTRUCTOR} or
     * {@link Messages#FAILURE_CLASS}.
     */
    private final Messages memberLabel;
    private String scenario;
    private String input;
    private String expected;
    private String actual;
    /** The raw values given to {@link #expected(Object)} / {@link #actual(Object)}, to detect rounding that hides a difference. */
    private Object expectedValue;
    private Object actualValue;
    private boolean rawValues;
    private int failedCases;
    private int totalCases;
    /** The hint shown below the block, e.g. on endless recursion or a different object; {@code null} for none. */
    private Messages hint;

    private Failure(String member, Messages memberLabel) {
        this.member = member;
        this.memberLabel = memberLabel;
    }

    /**
     * @param method the method whose behaviour is wrong (the Method line shows its name and parameter types)
     * @return a new failure
     */
    public static Failure of(MethodWrapper<?, ?> method) {
        return new Failure(method == null ? null : method.signature(), Messages.FAILURE_METHOD);
    }

    /**
     * @param constructor the constructor whose behaviour is wrong (the Constructor line shows its parameter types)
     * @return a new failure
     */
    public static Failure of(ConstructorWrapper<?> constructor) {
        return ofConstructor(constructor == null ? null : constructor.signature());
    }

    /**
     * @param signature the text of the Constructor line, e.g. {@code "Car(int)"}
     * @return a new failure
     */
    static Failure ofConstructor(String signature) {
        return new Failure(signature, Messages.FAILURE_CONSTRUCTOR);
    }

    /**
     * @param name the text of the Class line
     * @return a new failure
     */
    static Failure ofClass(String name) {
        return new Failure(name, Messages.FAILURE_CLASS);
    }

    /**
     * @param member the text of the Method line, e.g. {@code "toString()"}; {@code null} leaves the line out
     * @return a new failure
     */
    public static Failure of(String member) {
        return new Failure(member, Messages.FAILURE_METHOD);
    }

    /**
     * @param text what was checked, e.g. {@code "generated case 3, seed 2040003"}
     * @return this failure
     */
    public Failure scenario(String text) {
        this.scenario = Invocations.blankToNull(text);
        return this;
    }

    /**
     * @param text the input as it should be shown, e.g. {@code "volume = 12.50"}
     * @return this failure
     */
    public Failure input(String text) {
        this.input = Invocations.blankToNull(text);
        return this;
    }

    /**
     * Shows argument values in the Input line, formatted like {@link #format(Object)} and separated by commas.
     * No arguments leave the line out.
     *
     * @param args the argument values
     * @return this failure
     */
    public Failure arguments(Object... args) {
        this.input = args == null || args.length == 0 ? null : Invocations.describeArguments(args);
        return this;
    }

    /**
     * @param value the expected value, formatted with {@link #format(Object)}
     * @return this failure
     */
    public Failure expected(Object value) {
        this.expected = format(value);
        this.expectedValue = value;
        return this;
    }

    /**
     * @param value the actual value, formatted with {@link #format(Object)}
     * @return this failure
     */
    public Failure actual(Object value) {
        this.actual = format(value);
        this.actualValue = value;
        this.rawValues = true;
        return this;
    }

    /**
     * @param text the expected outcome as it should be shown (not formatted, strings are not quoted)
     * @return this failure
     */
    public Failure expectedText(String text) {
        this.expected = text;
        this.expectedValue = null;
        return this;
    }

    /**
     * @param text the actual outcome as it should be shown (not formatted, strings are not quoted)
     * @return this failure
     */
    public Failure actualText(String text) {
        this.actual = text;
        this.rawValues = false;
        return this;
    }

    /**
     * Shows an exception of the student code as actual outcome, e.g. {@code IllegalStateException: message}
     * (never with a stack trace). Errors of the virtual machine are shown the same way. A {@link StackOverflowError}
     * adds a hint on endless recursion, an {@link OutOfMemoryError} a hint on a loop that never stops growing.
     *
     * @param t the exception thrown by the student code
     * @return this failure
     */
    public Failure thrown(Throwable t) {
        this.actual = Invocations.describe(t);
        this.rawValues = false;
        this.hint = hintFor(t);
        return this;
    }

    /**
     * Like {@link #thrown(Throwable)} for a call that should have thrown another exception. If the thrown exception
     * (also one inside the wrapper of another thread, see {@link Invocations#levels(Throwable)}) is a different
     * class with the same simple name (e.g. an own class {@code UnsupportedOperationException} of the student), the
     * Expected and Actual lines show the full class names.
     *
     * @param expectedType the expected exception type
     * @param t the exception thrown by the student code
     */
    void thrownInsteadOf(Class<?> expectedType, Throwable t) {
        thrown(t);
        if (Invocations.levels(t).stream().map(Throwable::getClass)
                .anyMatch(c -> c != expectedType && c.getSimpleName().equals(expectedType.getSimpleName()))) {
            this.expected = Messages.FAILURE_EXPECTED_EXCEPTION.format(expectedType.getName());
            this.expectedValue = null;
            this.actual = Invocations.describe(t, Class::getName);
        }
    }

    /**
     * Adds the line "(n of m cases failed)" if more than one case was checked.
     *
     * @param failed the number of failed cases
     * @param total the number of all checked cases
     * @return this failure
     */
    public Failure cases(int failed, int total) {
        this.failedCases = failed;
        this.totalCases = total;
        return this;
    }

    /**
     * @return the block in the current language
     */
    public String message() {
        List<String[]> lines = new ArrayList<>();
        add(lines, memberLabel, member);
        add(lines, Messages.FAILURE_SCENARIO, scenario);
        add(lines, Messages.FAILURE_INPUT, input);
        String[] shown = shownValues();
        add(lines, Messages.FAILURE_EXPECTED, shown[0]);
        add(lines, Messages.FAILURE_ACTUAL, shown[1]);
        int width = Math.max(labelWidth(), memberLabel.get().length() + 1);
        StringBuilder out = new StringBuilder();
        for (String[] line : lines) {
            if (!out.isEmpty()) {
                out.append('\n');
            }
            String label = line[0] + ":";
            String indent = " ".repeat(width + 1);
            out.append(label).append(" ".repeat(width + 1 - label.length()))
                    .append(line[1].strip().replace("\n", "\n" + indent));
        }
        if (totalCases > 1) {
            out.append('\n').append(Messages.FAILURE_CASES.format(failedCases, totalCases));
        }
        if (hint != null) {
            out.append('\n').append(hint.get());
        }
        return out.toString();
    }

    /**
     * @return a failure with the block as message and without a cause, ready to be thrown
     */
    public AssertionError error() {
        AssertionError error = new AssertionError(message());
        BLOCKS.put(error, textsOnly());
        return error;
    }

    /**
     * Whether a failure was caused by the student code running out of a resource: a block of {@link #error()}
     * built with {@link #thrown(Throwable)} from a {@link StackOverflowError} or an {@link OutOfMemoryError} (also
     * as the cause of another exception), or any other throwable with such an error in its cause chain, also the
     * error itself. The message is not parsed: a block copied into a new {@link AssertionError} (e.g.
     * {@code new AssertionError(e.getMessage())}) is not recognized.
     *
     * @param t a failure, e.g. caught from a wrapper's {@code invoke}, from {@link #call(ThrowingSupplier)} or
     *          from {@code testGettersSetters}
     * @return whether it is a stack overflow or an out of memory error of the student code
     */
    public static boolean isResourceError(Throwable t) {
        Failure block = t instanceof AssertionError e ? BLOCKS.get(e) : null;
        return block != null ? block.isResourceError() : hintFor(t) != null;
    }

    /**
     * Shows a failure raised during a call, but not by the student code itself (e.g. a value that does not fit a
     * parameter or the expected type, an abstract method, an object of a class without {@code extends}), in the
     * layout of the call: a block of {@link #error()} gets the scenario of the call if it has none, any other
     * failure becomes a block with its message in the Actual line. Without scenario and input it is passed on
     * unchanged (e.g. a failure that Ares reports).
     *
     * @param e the failure
     * @param call the block of the call (member, scenario and input)
     * @return the failure to throw
     */
    static AssertionError inCall(AssertionError e, Failure call) {
        if (call.scenario == null && call.input == null) {
            return e;
        }
        Failure block = BLOCKS.get(e);
        if (block == null) {
            String message = e.getMessage() != null ? e.getMessage() : Invocations.describe(e);
            return call.actualText(message).error();
        }
        if (block.scenario != null || call.scenario == null) {
            return e;
        }
        return block.copy().scenario(call.scenario).error();
    }

    /**
     * Runs a check for every case and fails with one failure plus the line "(n of m cases failed)": the first
     * {@linkplain #isResourceError(Throwable) stack overflow or out of memory error}, so students see its hint,
     * otherwise the first failure. Only failures ({@link AssertionError}) are counted; any other exception passes
     * on at once. Call student code through the wrappers or {@link #call(ThrowingSupplier)}, which turn its
     * exceptions into failures. A block that already counts cases of its own (e.g. from {@code testGettersSetters})
     * keeps its count; a failure that is no block (e.g. from AssertJ) gets the line appended and keeps its type
     * and the expected and actual values of an {@link AssertionFailedError}.
     *
     * @param cases the cases, e.g. inputs or seeds
     * @param body the check of one case; it fails with an {@link AssertionError}, e.g. from {@link #error()}
     * @param <C> the type of a case
     */
    public static <C> void forEachCase(Iterable<C> cases, Consumer<? super C> body) {
        Objects.requireNonNull(cases, "cases");
        Objects.requireNonNull(body, "body");
        int total = 0;
        int failed = 0;
        AssertionError shown = null;
        boolean shownIsResource = false;
        for (C c : cases) {
            total++;
            try {
                body.accept(c);
            }
            catch (AssertionError e) {
                failed++;
                boolean resource = isResourceError(e);
                if (replaces(shown, shownIsResource, resource)) {
                    shown = e;
                    shownIsResource = resource;
                }
            }
        }
        if (shown == null) {
            return;
        }
        throw withCases(shown, failed, total);
    }

    /**
     * Creates one {@link DynamicTest} per case group, so that Artemis weights every group on its own and a student
     * whose code is right for some groups gets the points of those groups. Each test runs
     * {@link #forEachCase(Iterable, Consumer)} on the cases of its group:
     * <pre>{@code
     * @TestFactory
     * List<DynamicTest> chooseProp() {
     *     return Failure.caseGroupTestFactory("testChooseProp", key -> { ... },
     *             Failure.caseGroup("knownKeys", List.of("a", "b", "c", "d")),
     *             Failure.caseGroup("unknownKeys", List.of("x", "")));
     * }
     * }</pre>
     * The tests are named {@code name[group]}, e.g. {@code testChooseProp[knownKeys]}, in the order of the groups.
     *
     * <p>The cases are read and the body runs only inside the tests, so under the supervision and the timeout of
     * Ares. Each test first resets the state like {@link StaticStateReset} does before a test method (which also ends
     * all {@linkplain StaticMock static mocks}: start them in the body), so one group
     * cannot influence the next: prepare objects in the body, because JUnit runs {@code @BeforeEach} methods only
     * once for all groups.</p>
     *
     * @param name the common part of the test names, normally the name of the tested method with the prefix
     *             {@code test}; it must be unique in the exercise, because Artemis scores a result with two
     *             tests of the same name with 0
     * @param body the check of one case; it fails with an {@link AssertionError}, e.g. from {@link #error()}
     * @param groups the case groups, see {@link #caseGroup(String, Iterable)}
     * @param <C> the common type of the cases
     * @return one test per group, ready to be returned by a {@code @TestFactory} method
     * @throws IllegalArgumentException if the name is blank, there are no groups or two groups have the same name
     *                                  (ignoring case, as Artemis does)
     */
    @SafeVarargs
    public static <C> List<DynamicTest> caseGroupTestFactory(String name, Consumer<? super C> body,
                                                             CaseGroup<? extends C>... groups) {
        requireNotBlank(name, "The name of the test factory");
        Objects.requireNonNull(body, "body");
        if (groups.length == 0) {
            throw new IllegalArgumentException("Test factory " + name + " has no case groups");
        }
        List<DynamicTest> tests = new ArrayList<>();
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER); // Artemis ignores the case as well
        for (CaseGroup<? extends C> group : groups) {
            String testName = name + "[" + group.name() + "]";
            if (!names.add(testName)) {
                throw new IllegalArgumentException("Duplicate case group: " + testName);
            }
            tests.add(DynamicTest.dynamicTest(testName, CASE_GROUP_SOURCE, () -> runGroup(testName, group, body)));
        }
        return List.copyOf(tests);
    }

    /**
     * Names the cases that one test of {@link #caseGroupTestFactory(String, Consumer, CaseGroup[])} checks.
     *
     * @param name the name of the group as it appears in the test name
     * @param cases the cases
     * @param <C> the type of a case
     * @return the case group
     * @throws IllegalArgumentException if the name is blank
     */
    public static <C> CaseGroup<C> caseGroup(String name, Iterable<C> cases) {
        return new CaseGroup<>(name, cases);
    }

    /**
     * Cases that are graded together by one test, see {@link #caseGroup(String, Iterable)}.
     *
     * @param name the name of the group as it appears in the test name
     * @param cases the cases, read when the test of the group runs
     * @param <C> the type of a case
     */
    public record CaseGroup<C>(String name, Iterable<C> cases) {
        /**
         * @throws IllegalArgumentException if the name is blank
         */
        public CaseGroup {
            requireNotBlank(name, "The name of a case group");
            Objects.requireNonNull(cases, "cases");
        }
    }

    private static <C> void runGroup(String testName, CaseGroup<? extends C> group, Consumer<? super C> body) {
        StaticStateReset.resetAll();
        AtomicBoolean empty = new AtomicBoolean(true);
        forEachCase(group.cases(), c -> {
            empty.set(false);
            body.accept(c);
        });
        if (empty.get()) {
            throw new IllegalArgumentException("Case group " + testName + " has no cases, so it would always pass");
        }
    }

    private static void requireNotBlank(String text, String what) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(what + " must not be blank");
        }
    }

    /**
     * The rule of {@link #forEachCase(Iterable, Consumer)} and {@code testGettersSetters} for the one failure shown:
     * the first one, unless a later one is a stack overflow or out of memory error and the kept one is not.
     *
     * @param kept the failure kept so far, or {@code null} if there is none
     * @param keptIsResource whether the kept failure is a {@linkplain #isResourceError(Throwable) resource error}
     * @param nextIsResource whether the next failure is one
     * @return whether the next failure replaces the kept one
     */
    static boolean replaces(Object kept, boolean keptIsResource, boolean nextIsResource) {
        return kept == null || (!keptIsResource && nextIsResource);
    }

    /**
     * @return the failure with the line "(n of m cases failed)": a block of {@link #error()} that has no count yet
     *         is built again with it, any other failure gets the line appended to its message (keeping the
     *         expected and actual values of an {@link AssertionFailedError}); a block that already has its own
     *         count and a single case are passed on unchanged
     */
    private static AssertionError withCases(AssertionError shown, int failed, int total) {
        Failure block = BLOCKS.get(shown);
        if (total <= 1 || (block != null && block.totalCases > 1)) {
            return shown;
        }
        if (block != null) {
            return block.copy().cases(failed, total).error();
        }
        String message = Objects.toString(shown.getMessage(), shown.getClass().getSimpleName())
                + "\n" + Messages.FAILURE_CASES.format(failed, total);
        if (shown instanceof AssertionFailedError f) {
            return f.isExpectedDefined() && f.isActualDefined()
                    ? new AssertionFailedError(message, f.getExpected().getValue(), f.getActual().getValue())
                    : new AssertionFailedError(message);
        }
        return new AssertionError(message);
    }

    /**
     * @return whether this failure shows a {@link StackOverflowError} or an {@link OutOfMemoryError} (it has its hint)
     */
    boolean isResourceError() {
        return hint == Messages.FAILURE_STACK_OVERFLOW_HINT || hint == Messages.FAILURE_OUT_OF_MEMORY_HINT;
    }

    /**
     * Shows a hint below the block, e.g. {@link Messages#GETTERS_SETTERS_OTHER_OBJECT_HINT}.
     *
     * @param hint the hint, or {@code null} for none
     * @return this failure
     */
    Failure hint(Messages hint) {
        this.hint = hint;
        return this;
    }

    /**
     * @return the hint shown below the block, or {@code null} if there is none
     */
    Messages hint() {
        return hint;
    }

    /**
     * @return the expected and actual text as shown: values that only look equal after rounding (e.g. 2.5 and
     *         2.4999 both as 2.50) are shown exactly
     */
    private String[] shownValues() {
        if (rawValues && expected != null && expected.equals(actual)
                && expectedValue != null && !Invocations.sameContent(expectedValue, actualValue)) {
            return new String[] {Invocations.describeValueExactly(expectedValue),
                    Invocations.describeValueExactly(actualValue)};
        }
        return new String[] {expected, actual};
    }

    /**
     * @return a copy that shows the same lines but keeps only texts, so a remembered block does not keep the
     *         values of the student code alive and does not show a later change of them
     */
    Failure textsOnly() {
        Failure copy = copy();
        String[] shown = shownValues();
        copy.expected = shown[0];
        copy.actual = shown[1];
        copy.expectedValue = null;
        copy.actualValue = null;
        copy.rawValues = false;
        return copy;
    }

    /**
     * @return a new failure with the same lines
     */
    private Failure copy() {
        Failure copy = new Failure(member, memberLabel);
        copy.scenario = scenario;
        copy.input = input;
        copy.expected = expected;
        copy.actual = actual;
        copy.expectedValue = expectedValue;
        copy.actualValue = actualValue;
        copy.rawValues = rawValues;
        copy.failedCases = failedCases;
        copy.totalCases = totalCases;
        copy.hint = hint;
        return copy;
    }

    @Override
    public String toString() {
        return message();
    }

    /**
     * Formats a value the same way in every failure message: {@code double} and {@code float} values with
     * {@link LevenshteinSettings#getDecimals()} decimals (dot as separator), strings and every other
     * {@link CharSequence} (e.g. a {@link StringBuilder}) in double quotes, characters in single quotes,
     * {@code null}, arrays and collections in brackets, very long values cut.
     *
     * @param value any value
     * @return the formatted value
     */
    public static String format(Object value) {
        return Invocations.describeValue(value);
    }

    /**
     * Runs student code and turns an exception or error it throws into a failure block (Actual: the exception),
     * also an error of the virtual machine such as {@link OutOfMemoryError}. Failures ({@link AssertionError}) and
     * security violations are passed on unchanged, also out of the {@link java.util.concurrent.ExecutionException}
     * or {@link java.util.concurrent.CompletionException} of another thread; a security violation reported by Ares
     * out of any other exception, too.
     *
     * @param code the code to run, e.g. {@code () -> wrapper.invokeRaw(...)} or a call of a student method
     * @param <R> the result type
     * @return the result of the code
     */
    public static <R> R call(ThrowingSupplier<R> code) {
        try {
            return code.get();
        }
        catch (Throwable t) {
            Invocations.rethrowIfCritical(t);
            throw new Failure(null, Messages.FAILURE_METHOD).thrown(t).error();
        }
    }

    /**
     * Like {@link #call(ThrowingSupplier)} for code without a result.
     *
     * @param code the code to run
     */
    public static void call(ThrowingRunnable code) {
        call(() -> {
            code.run();
            return null;
        });
    }

    /**
     * Code that returns a value and may throw anything.
     *
     * @param <R> the result type
     */
    @FunctionalInterface
    public interface ThrowingSupplier<R> {
        /**
         * @return the result
         * @throws Throwable anything
         */
        R get() throws Throwable;
    }

    /**
     * Code without a result that may throw anything.
     */
    @FunctionalInterface
    public interface ThrowingRunnable {
        /**
         * @throws Throwable anything
         */
        void run() throws Throwable;
    }

    private static void add(List<String[]> lines, Messages label, String value) {
        if (value != null) {
            lines.add(new String[] {label.get(), value});
        }
    }

    /**
     * @return the length of the longest label (with colon) of the current language, so all values line up
     */
    private static int labelWidth() {
        int width = 0;
        for (Messages label : new Messages[] {Messages.FAILURE_METHOD, Messages.FAILURE_SCENARIO,
                Messages.FAILURE_INPUT, Messages.FAILURE_EXPECTED, Messages.FAILURE_ACTUAL}) {
            width = Math.max(width, label.get().length() + 1);
        }
        return width;
    }

    /**
     * @param types parameter types
     * @return their simple names separated by commas, e.g. {@code double, String[]}
     */
    static String simpleNames(Class<?>[] types) {
        return java.util.Arrays.stream(types).map(Class::getSimpleName)
                .collect(java.util.stream.Collectors.joining(", "));
    }

    /**
     * @param t the exception thrown by the student code
     * @return the hint for an error of the virtual machine in its cause chain, or {@code null} if there is none
     */
    private static Messages hintFor(Throwable t) {
        for (int i = 0; t != null && i < 5; i++, t = Invocations.causeOf(t)) {
            t = Invocations.firstFailure(t);
            if (t instanceof StackOverflowError) {
                return Messages.FAILURE_STACK_OVERFLOW_HINT;
            }
            if (t instanceof OutOfMemoryError) {
                return Messages.FAILURE_OUT_OF_MEMORY_HINT;
            }
        }
        return null;
    }
}
