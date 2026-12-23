package io.github.valentinherrmann.levenshtein;

import de.tum.cit.ase.ares.api.util.ReflectionTestUtils;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.assertj.core.api.Assertions;

/**
 * Invocation of student code through Ares 2's {@link ReflectionTestUtils}.
 *
 * <p>The rethrowing variants are used, so an exception thrown by student code reaches the framework
 * unchanged (instead of being wrapped into a generic failure). Ares' own failures for wrong arguments
 * or inaccessible members arrive as {@link AssertionError}.</p>
 */
final class Invocations {

    /** Elements of an array or collection shown before the rest is summarised as {@code … (+n)}. */
    static final int MAX_ELEMENTS = 10;

    /** Characters of a single value (e.g. a long string or {@code toString()}) shown before it is cut. */
    static final int MAX_VALUE_LENGTH = 80;

    /** Characters of a whole argument list shown before it is cut. */
    static final int MAX_ARGUMENTS_LENGTH = 300;

    /** Characters of the message of an exception shown before it is cut. */
    static final int MAX_MESSAGE_LENGTH = 1000;

    /** Causes followed, e.g. in the wrappers of other threads (also guards against causes that never end or form a circle). */
    private static final int MAX_WRAPPERS = 100;

    /** Nesting depth of arrays, collections and causes shown (also guards against an array that contains itself). */
    private static final int MAX_DEPTH = 3;

    private static final String ELLIPSIS = "…";

    /** The module and class loader part of a JVM message, e.g. {@code " (A is in unnamed module of loader 'app')"}. */
    private static final Pattern MODULE_DETAILS =
            Pattern.compile(" \\([^()]*\\b(?:is|are) in (?:unnamed )?module\\b[^()]*\\)");

    /** The suffix of a subclass that the framework generated (mocks, overrides), e.g. {@code "$ByteBuddy$WrnzYUgR"}. */
    private static final Pattern GENERATED_SUFFIX = Pattern.compile("\\$ByteBuddy\\$\\w+");

    /** The start of the names of all classes of Ares. */
    private static final String ARES = "de.tum.cit.ase.ares.";

    /**
     * What the JVM keeps of a {@link SecurityException} that ended a static initializer, see {@link #raisedByAres}. It
     * cuts a very long text, with the thread at its end.
     */
    private static final Pattern KEPT_SECURITY_EXCEPTION = Pattern.compile(
            "Exception java\\.lang\\.SecurityException: (.*?)(?: \\[in thread \"[^\"]*\"])?", Pattern.DOTALL);

    private Invocations() {
    }

    /** The first failure of each class whose initialisation failed here, by its name. */
    private static final Map<String, Throwable> FAILED_INITIALISATIONS = new ConcurrentHashMap<>();

    /**
     * Initialises a class. The JVM reports why an initialisation failed only once, so the failure is kept for later
     * calls and for {@link #firstFailure(Throwable)}.
     *
     * @return {@code null}, or why the class cannot be initialised
     */
    static Throwable initialisationFailure(Class<?> c) {
        try {
            Class.forName(c.getName(), true, c.getClassLoader());
            return null;
        }
        catch (Throwable t) {
            return FAILED_INITIALISATIONS.computeIfAbsent(c.getName(), name -> t);
        }
    }

    /**
     * @return for the {@link NoClassDefFoundError} of a class whose first failure was kept, that failure; otherwise the
     *         throwable itself
     */
    static Throwable firstFailure(Throwable t) {
        if (t instanceof NoClassDefFoundError && t.getMessage() != null) {
            Throwable first = FAILED_INITIALISATIONS.get(t.getMessage().replace("Could not initialize class ", ""));
            if (first != null) {
                return first;
            }
        }
        return t;
    }

    static Object invoke(Method method, Object target, Object... args) throws Throwable {
        if (Modifier.isStatic(method.getModifiers())) {
            initialise(method.getDeclaringClass());
        }
        return ReflectionTestUtils.invokeNonPublicMethodRethrowing(target, method, args);
    }

    static Object newInstance(Constructor<?> constructor, Object... args) throws Throwable {
        initialise(constructor.getDeclaringClass());
        return ReflectionTestUtils.newInstanceFromNonPublicConstructorRethrowing(constructor, args);
    }

    /**
     * Initialises the class of a static method or constructor just before its call, which would do it anyway:
     * {@link ReflectionTestUtils} drops the exception of a static initializer and only names the method. As there, a
     * failed initialisation fails the test, also one that expects an exception, and an error (e.g. a
     * {@link StackOverflowError}) is thrown as it is.
     */
    private static void initialise(Class<?> c) {
        Throwable failure = initialisationFailure(c);
        rethrowIfCritical(failure);
        if (failure instanceof ExceptionInInitializerError) {
            Assertions.fail(Messages.CLASS_INITIALIZATION_FAILED.format(studentClass(c).getSimpleName(), describe(failure)));
        }
        if (failure instanceof Error e) {
            throw e;
        }
    }

    /**
     * Rethrows throwables that must never be turned into an ordinary test failure:
     * assertion failures (they already are failures, often from Ares) and security violations reported by
     * Ares. Errors of the virtual machine thrown by the student code ({@link StackOverflowError} for endless
     * recursion, {@link OutOfMemoryError} for a loop that never stops growing, ...) are mistakes of the student
     * code and are reported like an exception (with a hint, see {@link Failure#thrown(Throwable)}).
     * Both are found inside the wrapper of another thread, too, and the exception of Ares inside any other exception;
     * they are thrown without it (see {@link #unwrap(Throwable)}).
     *
     * @param t the throwable caught while running student code
     */
    static void rethrowIfCritical(Throwable t) {
        Throwable cause = unwrap(t);
        if (cause instanceof AssertionError e) {
            throw e;
        }
        if (cause instanceof SecurityException e) {
            throw e;
        }
    }

    /**
     * The exception that decides how a throwable of the student code is reported: the exception of Ares if it is among
     * the causes (see {@link #blockedOperation(Throwable)}), otherwise the one that a task of the student code threw in
     * another thread. {@code Future.get()} and {@code CompletableFuture.join()} wrap that one into an
     * {@link ExecutionException} or {@link CompletionException} (also into both). Any other throwable, also one with a
     * cause, is returned unchanged.
     *
     * @param t the throwable caught while running student code
     * @return the exception of Ares, or the first cause that is no wrapper of another thread; a wrapper without a
     *         (readable) cause is returned itself, and one of the wrappers if their causes never end
     */
    static Throwable unwrap(Throwable t) {
        SecurityException blocked = blockedOperation(t);
        return blocked != null ? blocked : levels(t).getLast();
    }

    /**
     * Searches a throwable and all its causes, whatever their types, for an exception with which Ares blocked an
     * operation of the student code. A {@link SecurityException} that the student code created itself does not count.
     *
     * @param t the throwable caught while running student code (may be {@code null})
     * @return the exception of Ares, or {@code null} if there is none
     */
    private static SecurityException blockedOperation(Throwable t) {
        Throwable current = t;
        for (int i = 0; current != null && i < MAX_WRAPPERS; i++) {
            SecurityException blocked = raisedByAres(current);
            if (blocked != null) {
                return blocked;
            }
            try {
                Throwable first = firstFailure(current);
                current = first != current ? first : current.getCause();
            }
            catch (Throwable broken) {
                current = broken; // the methods of an exception class of the student are student code
            }
        }
        return null;
    }

    /**
     * Tells the exceptions of Ares from those of the student code. Of an exception that ended a static initializer,
     * the JVM keeps only the text and the stack trace, as cause of the {@link NoClassDefFoundError} of each later use
     * of the class.
     *
     * @return the exception of Ares (a new one with the text that was kept), or {@code null} if it is none
     */
    private static SecurityException raisedByAres(Throwable t) {
        // only these classes: getStackTrace() and getMessage() of a class of the student are student code
        boolean kept = t.getClass() == ExceptionInInitializerError.class && t.getMessage() != null;
        if ((!kept && t.getClass() != SecurityException.class) || !origin(t).startsWith(ARES)) {
            return null;
        }
        if (!kept) {
            return (SecurityException) t;
        }
        Matcher text = KEPT_SECURITY_EXCEPTION.matcher(t.getMessage());
        if (!text.matches()) {
            return null;
        }
        SecurityException blocked = new SecurityException(text.group(1));
        blocked.setStackTrace(t.getStackTrace());
        return blocked;
    }

    /**
     * @param t the throwable caught while running student code
     * @return the throwable and, as long as it is a wrapper of another thread, its causes from the outside to the
     *         inside (see {@link #unwrap(Throwable)})
     */
    static List<Throwable> levels(Throwable t) {
        return levels(t, MAX_WRAPPERS);
    }

    private static List<Throwable> levels(Throwable t, int limit) {
        List<Throwable> levels = new ArrayList<>();
        levels.add(t);
        while (levels.size() <= limit
                && (levels.getLast() instanceof ExecutionException || levels.getLast() instanceof CompletionException)) {
            Throwable cause = causeOf(levels.getLast(), limit - 1);
            if (cause == null) {
                break;
            }
            levels.add(cause);
        }
        return levels;
    }

    /**
     * {@code getCause()} of an exception class of the student is student code: it may throw itself or return
     * another object each time.
     *
     * @return the cause, or {@code null} if there is none or it could not be read
     */
    static Throwable causeOf(Throwable t) {
        return causeOf(t, MAX_WRAPPERS);
    }

    /**
     * @param limit how many wrappers to follow in what {@code getCause()} throws: its {@code getCause()} may throw, too
     */
    private static Throwable causeOf(Throwable t, int limit) {
        try {
            return t.getCause();
        }
        catch (Throwable broken) {
            if (levels(broken, limit).getLast() instanceof SecurityException e) {
                throw e;
            }
            return null;
        }
    }

    /**
     * The exception a test expects ({@code invokeExpectingException}): the one the student code threw or, if that
     * is a wrapper of another thread, the outermost matching one inside it (see {@link #levels(Throwable)}).
     *
     * @param expected the exception type the test expects
     * @param t the throwable caught while running student code
     * @param <X> the exception type
     * @return the expected exception, or {@code null} if the student code threw something else
     */
    static <X extends Throwable> X findExpected(Class<X> expected, Throwable t) {
        for (Throwable candidate : levels(t)) {
            if (isExpected(expected, candidate)) {
                return expected.cast(candidate);
            }
        }
        return null;
    }

    /**
     * Whether a throwable of student code is the exception a test expects
     * ({@code invokeExpectingException}). A security violation reported by Ares, an assertion failure and an
     * error of the virtual machine only count if the test asks for exactly that kind (the expected type is that
     * class or a subclass of it): expecting a supertype such as {@link RuntimeException} or {@link Throwable}
     * must not turn a sandbox violation or a stack overflow into a passed test. The same holds for a wrapper of
     * another thread that contains one of them and for any exception with the exception of Ares among its causes, also
     * if the test expects the wrapper (see {@link #unwrap(Throwable)}).
     *
     * @param expected the exception type the test expects
     * @param t the throwable caught while running student code
     * @return whether the throwable is accepted as the expected exception
     */
    static boolean isExpected(Class<? extends Throwable> expected, Throwable t) {
        if (!expected.isInstance(t)) {
            return false;
        }
        Throwable cause = unwrap(t);
        for (Class<?> kind : NOT_EXPECTED_AS_SUPERTYPE) {
            if (kind.isInstance(cause)) {
                // the exception of Ares inside an own SecurityException of the student is not that own one
                return kind.isAssignableFrom(expected) && expected.isInstance(cause);
            }
        }
        return true;
    }

    /** The kinds of throwables that are only accepted if a test expects exactly that kind, see {@link #isExpected}. */
    private static final List<Class<?>> NOT_EXPECTED_AS_SUPERTYPE =
            List.of(SecurityException.class, AssertionError.class, VirtualMachineError.class);

    /**
     * @param t a throwable
     * @return a short, student-readable description like {@code IllegalArgumentException: year < 0}; a very long
     *         message is cut after {@value #MAX_MESSAGE_LENGTH} characters; the wrapper of another thread is shown
     *         with the exception inside it, e.g. {@code ExecutionException: IllegalStateException: boom}, or with
     *         the first wrapper inside it that has a text of its own
     */
    static String describe(Throwable t) {
        return describe(t, Class::getSimpleName);
    }

    /**
     * Like {@link #describe(Throwable)}, with the exception classes named by {@code name}.
     */
    static String describe(Throwable t, Function<Class<?>, String> name) {
        return describe(t, name, 0);
    }

    private static String describe(Throwable t, Function<Class<?>, String> name, int depth) {
        if (t == null) {
            return "<none>";
        }
        Throwable first = firstFailure(t);
        if (first != t) {
            return describe(first, name, depth);
        }
        // the message of an ExceptionInInitializerError is null; its cause is the exception of the static initializer
        Throwable inside = t instanceof ExceptionInInitializerError ? causeOf(t) : firstWithText(t);
        if (inside != null && inside != t && depth < MAX_DEPTH) {
            String description = describe(inside, name, depth + 1);
            return inside.getClass() == t.getClass() ? description : name.apply(t.getClass()) + ": " + description;
        }
        String message = messageOf(t);
        if (message != null) {
            // e.g. a ClassCastException: "(A and B are in unnamed module of loader 'app')" is no help to students
            message = MODULE_DETAILS.matcher(message).replaceAll("");
            // the student's class instead of the subclass generated for a mock or override (e.g. in a ClassCastException)
            message = GENERATED_SUFFIX.matcher(message).replaceAll("");
        }
        if (t instanceof AssertionError && message != null && !message.isBlank() && raisedByFramework(t)) {
            // a failure of the framework or Ares (e.g. of a mock) raised inside the student code: show its text only
            return message;
        }
        return name.apply(t.getClass()) + (message == null || message.isBlank() ? "" : ": " + message);
    }

    /**
     * @return the first of the {@link #levels(Throwable)} with a text of its own, or the innermost one. The default
     *         message of a wrapper, the {@code toString()} of its cause, is no text of its own
     */
    private static Throwable firstWithText(Throwable t) {
        List<Throwable> levels = levels(t);
        for (int i = 0; i < levels.size() - 1; i++) {
            String message = messageOf(levels.get(i));
            if (message != null && !message.isBlank()
                    && !message.equals(read(levels.get(i + 1)::toString, "toString()"))) {
                return levels.get(i);
            }
        }
        return levels.getLast();
    }

    /** Whether the innermost frame is code of this framework or of Ares, not of the student. */
    private static boolean raisedByFramework(Throwable t) {
        String origin = origin(t);
        String originPackage = origin.substring(0, Math.max(origin.lastIndexOf('.'), 0));
        return originPackage.equals(Invocations.class.getPackageName()) || origin.startsWith(ARES);
    }

    /** @return the name of the class of the innermost frame, or an empty text without a stack trace */
    private static String origin(Throwable t) {
        StackTraceElement[] trace = t.getStackTrace();
        return trace.length == 0 ? "" : trace[0].getClassName();
    }

    /**
     * The class to name for an object of {@code c}: a subclass generated by the framework (mock, object of an
     * abstract class) is named by the student class it extends.
     *
     * @param c the class of an object
     * @return the student class
     */
    static Class<?> studentClass(Class<?> c) {
        Class<?> result = c;
        while (result.getName().contains("$ByteBuddy$") && result.getSuperclass() != null) {
            result = result.getSuperclass();
        }
        return result;
    }

    /**
     * {@code getMessage()} of an exception class of the student is student code: it may throw itself or return a
     * text of any length.
     *
     * @return the message, cut if very long, or a note that it could not be read
     */
    private static String messageOf(Throwable t) {
        return read(t::getMessage, "getMessage()");
    }

    private static String read(Supplier<String> text, String method) {
        try {
            String message = text.get();
            return message == null ? null : cut(message, MAX_MESSAGE_LENGTH);
        }
        catch (Throwable broken) {
            rethrowIfMessageMustNotHideIt(broken);
            return "(" + method + " threw " + broken.getClass().getSimpleName() + ")";
        }
    }

    /**
     * Compares the arguments of two calls by content, as {@link Arrays#deepEquals(Object[], Object[])} does.
     * {@code equals} of an argument may be student code: if it throws, the arguments count as different. Two
     * {@link StringBuilder}s are different arguments, also with the same text: each may be changed later.
     *
     * @param a the arguments of one call (may be {@code null})
     * @param b the arguments of the other call (may be {@code null})
     * @return whether both calls have equal arguments
     */
    static boolean sameArguments(Object[] a, Object[] b) {
        try {
            return Arrays.deepEquals(a, b);
        }
        catch (Throwable broken) {
            rethrowIfMessageMustNotHideIt(broken);
            return false;
        }
    }

    /**
     * Compares two values by content: arrays element by element, and the text of strings, {@link StringBuilder}s
     * and {@link StringBuffer}s (which only compare identity in {@code equals}). Everything else, also a
     * collection and a {@link CharSequence} class of the student, is compared with its own {@code equals}.
     *
     * @param a a value
     * @param b another value
     * @return whether both have the same content
     */
    static boolean sameContent(Object a, Object b) {
        if (a == b) {
            return true; // also ends the comparison of an array that contains itself
        }
        if (isText(a) && isText(b)) {
            return a.toString().equals(b.toString());
        }
        if (a instanceof Object[] first && b instanceof Object[] second) {
            if (first.length != second.length) {
                return false;
            }
            for (int i = 0; i < first.length; i++) {
                if (!sameContent(first[i], second[i])) {
                    return false;
                }
            }
            return true;
        }
        return Objects.deepEquals(a, b);
    }

    /**
     * @param value any value
     * @return whether the value is a text of the JDK, which can be read without running student code
     */
    static boolean isText(Object value) {
        return value instanceof String || value instanceof StringBuilder || value instanceof StringBuffer;
    }

    /**
     * Copies the arguments of a call, with arrays (also nested ones, up to {@value #MAX_DEPTH} levels) copied, so
     * that a later change of an array does not change the copy. Other objects are kept as they are.
     *
     * @param args the arguments
     * @return the copy
     */
    static Object[] copyArrays(Object[] args) {
        Object[] copy = args.clone();
        for (int i = 0; i < copy.length; i++) {
            copy[i] = copyArray(copy[i], MAX_DEPTH);
        }
        return copy;
    }

    /**
     * Copies a value whose content can change in place: an array (also nested ones and the texts in it, up to
     * {@value #MAX_DEPTH} levels), a {@link StringBuilder} or a {@link StringBuffer}. The copy has the
     * {@link #sameContent(Object, Object) same content} and keeps it if the original changes later, and vice versa.
     * Any other value, also a collection and an object in an array, is returned itself.
     *
     * @param value any value
     * @return the copy, or the value itself
     */
    static Object copyContent(Object value) {
        return copyContent(value, MAX_DEPTH);
    }

    private static Object copyContent(Object value, int levels) {
        if (value instanceof StringBuilder text) {
            return new StringBuilder(text);
        }
        if (value instanceof StringBuffer text) {
            return new StringBuffer(text);
        }
        if (levels > 0 && value instanceof Object[] objects) {
            Object[] copy = objects.clone();
            for (int i = 0; i < copy.length; i++) {
                copy[i] = copyContent(copy[i], levels - 1);
            }
            return copy;
        }
        return copyArray(value, 0); // an array of a primitive type; every other value is kept
    }

    /**
     * @return the number of array elements that {@link #copyArrays(Object[])} copies
     */
    static long countElements(Object[] args) {
        long count = 0;
        for (Object arg : args) {
            count += countElements(arg, MAX_DEPTH);
        }
        return count;
    }

    private static long countElements(Object value, int levels) {
        if (value == null || !value.getClass().isArray()) {
            return 0;
        }
        long count = Array.getLength(value);
        if (levels > 1 && value instanceof Object[] objects) {
            for (Object element : objects) {
                count += countElements(element, levels - 1);
            }
        }
        return count;
    }

    private static Object copyArray(Object value, int levels) {
        if (value == null || !value.getClass().isArray()) {
            return value;
        }
        if (value instanceof Object[] objects) {
            Object[] copy = objects.clone();
            if (levels > 1) {
                for (int i = 0; i < copy.length; i++) {
                    copy[i] = copyArray(copy[i], levels - 1);
                }
            }
            return copy;
        }
        int length = Array.getLength(value);
        Object copy = Array.newInstance(value.getClass().getComponentType(), length);
        System.arraycopy(value, 0, copy, 0, length);
        return copy;
    }

    /**
     * Checks the arguments for a constructor or method before it is called and normalises them.
     * A wrong number of arguments is an error of the test, not of the student, so it is reported as
     * {@link IllegalArgumentException} with a hint on the most common cause: Java spreads an object array
     * passed to an {@code Object...} parameter into several arguments ({@code (Object) array} prevents that).
     * A number (or character) for a parameter of another numeric type, e.g. {@code 2.5} for the student's
     * {@code float}, is converted as in {@link Utils#safeCast(Object, Class)}; a value that does not fit fails
     * the test with a readable message. An array passed for several parameters of the same type is converted once, so
     * the student's code gets the same array for all of them.
     *
     * @param parameterTypes the parameter types of the student's constructor or method
     * @param args the arguments as passed to the {@code Object...} parameter (may be {@code null})
     * @param signature the signature for the message
     * @return the arguments to pass on (a new array); {@code null} becomes one {@code null} argument for a single
     *         parameter and no arguments otherwise
     * @throws IllegalArgumentException if the arguments cannot fit the parameters
     */
    static Object[] checkArguments(Class<?>[] parameterTypes, Object[] args, String signature) {
        Object[] passed = normalizeNull(parameterTypes, args);
        Object[] actual = passed.clone();
        if (actual.length != parameterTypes.length) {
            throw new IllegalArgumentException(signature + " expects " + parameterTypes.length + " argument(s), but "
                    + actual.length + " were passed: (" + describeArguments(actual) + ")." + arrayHint(parameterTypes));
        }
        for (int i = 0; i < actual.length; i++) {
            Class<?> type = parameterTypes[i];
            Object arg = actual[i];
            if (arg == null) {
                continue;
            }
            if (type.isArray() && !type.isInstance(arg) && !arg.getClass().isArray()) {
                throw new IllegalArgumentException(signature + " expects an array of type " + type.getSimpleName()
                        + " as argument " + (i + 1) + ", but got " + describeValue(arg) + " ("
                        + arg.getClass().getSimpleName() + ")." + arrayHint(parameterTypes));
            }
            boolean number = Utils.isNumericOrChar(type) && (arg instanceof Number || arg instanceof Character);
            if (number || Utils.isSameBoxed(type, arg.getClass())) {
                int same = sameArgumentBefore(i, passed, parameterTypes);
                Object converted = same >= 0 ? actual[same] : Utils.convertValue(arg, type);
                if (converted == null) {
                    Assertions.fail(Messages.ARGUMENT_DOES_NOT_FIT.format(i + 1, describeValueExactly(arg),
                            type.getSimpleName(), signature));
                }
                actual[i] = converted;
            }
        }
        return actual;
    }

    /**
     * @return the index of an earlier parameter of the same type that gets the same object, or -1
     */
    private static int sameArgumentBefore(int index, Object[] passed, Class<?>[] parameterTypes) {
        for (int i = 0; i < index; i++) {
            if (passed[i] == passed[index] && parameterTypes[i] == parameterTypes[index]) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Runs a call and then writes changes of a converted array argument back into the array the test passed, also
     * if the call throws: the test sees what the student's code did to its array. Fails if the call returned
     * normally and the changed array does not fit.
     *
     * @param passed the arguments as passed by the test
     * @param args the arguments of the call, see {@link #checkArguments}
     * @param call the call
     * @return the result of the call
     */
    static <R> R withArraysCopiedBack(Object[] passed, Object[] args, Failure.ThrowingSupplier<R> call) throws Throwable {
        Object[] before = copyConvertedArrays(passed, args);
        R result;
        try {
            result = call.get();
        }
        catch (Throwable t) {
            copyFittingArraysBack(passed, args, before);
            throw t;
        }
        copyArraysBack(passed, args, before);
        return result;
    }

    /**
     * Like {@link #withArraysCopiedBack}, but for a call that should throw: a changed array that does not fit is
     * ignored, because only the outcome of the call is reported.
     */
    static void expectingThrow(Object[] passed, Object[] args, Failure.ThrowingRunnable call) throws Throwable {
        Object[] before = copyConvertedArrays(passed, args);
        try {
            call.run();
        }
        finally {
            copyFittingArraysBack(passed, args, before);
        }
    }

    /**
     * @return a copy of each converted array before the call; {@code null} for every other argument, so that a call
     *         with a large array of the right type stays fast
     */
    private static Object[] copyConvertedArrays(Object[] passed, Object[] args) {
        Object[] before = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            before[i] = args[i] == null || args[i] == passed[i] ? null : copyArray(args[i], Integer.MAX_VALUE);
        }
        return before;
    }

    private static void copyFittingArraysBack(Object[] passed, Object[] args, Object[] before) {
        try {
            copyArraysBack(passed, args, before);
        }
        catch (AssertionError misfit) {
            // the outcome of the call is reported
        }
    }

    /**
     * Only copies the elements the call changed: if the test passed one array for two parameters of different types,
     * the changes made through one of them are not overwritten by the old values of the other.
     */
    private static void copyArraysBack(Object[] passed, Object[] args, Object[] before) {
        for (int i = 0; i < args.length; i++) {
            if (args[i] != null && args[i].getClass().isArray() && args[i] != passed[i]) {
                Object converted = Utils.safeCast(args[i], passed[i].getClass());
                for (int j = 0; j < Array.getLength(converted); j++) {
                    if (!Objects.deepEquals(Array.get(args[i], j), Array.get(before[i], j))) {
                        Array.set(passed[i], j, Array.get(converted, j));
                    }
                }
            }
        }
    }

    /**
     * @return the arguments, with {@code null} (no array) as one {@code null} argument for a single parameter
     *         and as no arguments otherwise
     */
    static Object[] normalizeNull(Class<?>[] parameterTypes, Object[] args) {
        return args != null ? args : parameterTypes.length == 1 ? new Object[] {null} : new Object[0];
    }

    private static String arrayHint(Class<?>[] parameterTypes) {
        boolean arrayParameter = Arrays.stream(parameterTypes).anyMatch(t -> t.isArray() && !t.getComponentType().isPrimitive());
        return arrayParameter
                ? " Note: Java spreads an object array passed to an Object... parameter into several arguments;"
                  + " pass a single array argument as (Object) array."
                : "";
    }

    /**
     * An array or JDK collection as it was before a call: its first {@value #MAX_ELEMENTS} elements and its size.
     * Shown like the array or collection itself.
     */
    record Snapshot(List<Object> head, int size) {
    }

    /**
     * Takes the arguments of a call as they are <b>before</b> the call, for the failure message: arrays and JDK
     * collections (also nested ones) become {@link Snapshot}s and a {@link StringBuilder} the start of its text, so a
     * change made by the student's code is not shown as the passed value. Other objects (and collections of student
     * classes, which are not iterated before the call) are kept as they are. The cost does not depend on the size of
     * an array or collection.
     *
     * @param args the arguments of a call
     * @return the snapshot of each argument
     */
    static Object[] snapshotArguments(Object[] args) {
        Object[] snapshot = args.clone();
        for (int i = 0; i < snapshot.length; i++) {
            snapshot[i] = snapshot(snapshot[i], 0);
        }
        return snapshot;
    }

    private static Object snapshot(Object value, int depth) {
        if (isText(value)) {
            CharSequence text = (CharSequence) value;
            return text.subSequence(0, Math.min(text.length(), MAX_VALUE_LENGTH + 1)).toString();
        }
        if (value == null || depth >= MAX_DEPTH) {
            return value;
        }
        try {
            if (value.getClass().isArray()) {
                int length = Array.getLength(value);
                List<Object> head = new ArrayList<>();
                for (int i = 0; i < Math.min(length, MAX_ELEMENTS); i++) {
                    head.add(snapshot(Array.get(value, i), depth + 1));
                }
                return new Snapshot(head, length);
            }
            if (value instanceof Collection<?> collection && value.getClass().getName().startsWith("java.")) {
                List<Object> head = new ArrayList<>();
                for (Object element : collection) {
                    if (head.size() == MAX_ELEMENTS) {
                        break;
                    }
                    head.add(snapshot(element, depth + 1));
                }
                return new Snapshot(head, collection.size());
            }
        }
        catch (RuntimeException e) {
            // e.g. a concurrently changed collection: show it as it is later
        }
        return value;
    }

    /**
     * @param context supplies a text for the failure message; may be {@code null}, return {@code null} or throw
     * @param message a failure message
     * @return the message with the text of {@code context} in a line in front of it, if there is one
     */
    static String withContext(Supplier<String> context, String message) {
        String text = contextText(context);
        return text == null ? message : text + "\n" + message;
    }

    /**
     * @param context supplies a text for the failure message; may be {@code null}, return {@code null} or throw
     * @return the stripped text, or {@code null} if there is none
     */
    static String contextText(Supplier<String> context) {
        if (context == null) {
            return null;
        }
        try {
            return blankToNull(context.get());
        }
        catch (RuntimeException e) {
            return null; // a broken context must not hide the actual failure
        }
    }

    /**
     * @param text a text for a failure message (may be {@code null})
     * @return the stripped text, or {@code null} if it is {@code null} or blank
     */
    static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    /**
     * @param args argument values
     * @return the values separated by commas, e.g. {@code 2.5, "text", [1, 2, 3]}, cut if very long
     * @see #describeValue(Object)
     */
    static String describeArguments(Object[] args) {
        if (args == null) {
            return "null";
        }
        String joined = Arrays.stream(args).map(Invocations::describeValue).collect(Collectors.joining(", "));
        return cut(joined, MAX_ARGUMENTS_LENGTH);
    }

    /**
     * A student-readable representation of a value: strings and every other {@link CharSequence} (shown with its
     * {@code toString()}) in double quotes, characters in single quotes, arrays and collections with their elements
     * (at most {@value #MAX_ELEMENTS}), long values cut.
     *
     * @param value any value
     * @return the representation
     */
    static String describeValue(Object value) {
        return describeValue(value, 0, false);
    }

    /**
     * Like {@link #describeValue(Object)}, but {@code double} and {@code float} values with full precision (as in
     * Java, e.g. {@code 2.4999}), for values whose difference would be hidden by rounding.
     *
     * @param value any value
     * @return the representation
     */
    static String describeValueExactly(Object value) {
        return describeValue(value, 0, true);
    }

    private static String describeValue(Object value, int depth, boolean exact) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Character c) {
            return "'" + c + "'";
        }
        if (value instanceof Double || value instanceof Float) {
            return exact ? String.valueOf(value) : formatDecimal(((Number) value).doubleValue());
        }
        boolean container = value.getClass().isArray() || value instanceof Collection<?> || value instanceof Snapshot;
        if (container && depth >= MAX_DEPTH) {
            return "[" + ELLIPSIS + "]";
        }
        if (value instanceof Snapshot snapshot) {
            return describeElements(snapshot.head(), snapshot.size(), depth, exact);
        }
        if (value.getClass().isArray()) {
            int length = Array.getLength(value);
            List<Object> elements = new ArrayList<>();
            for (int i = 0; i < Math.min(length, MAX_ELEMENTS); i++) {
                elements.add(Array.get(value, i));
            }
            return describeElements(elements, length, depth, exact);
        }
        if (value instanceof Collection<?> collection) {
            try {
                List<Object> elements = collection.stream().limit(MAX_ELEMENTS).collect(Collectors.toList());
                return describeElements(elements, collection.size(), depth, exact);
            }
            catch (Throwable t) {
                rethrowIfMessageMustNotHideIt(t);
                // fall back to toString()
            }
        }
        try {
            String text = cut(String.valueOf(value), MAX_VALUE_LENGTH);
            return value instanceof CharSequence ? "\"" + text + "\"" : text;
        }
        catch (Throwable t) {
            // e.g. a StackOverflowError of toString() of two objects that refer to each other
            rethrowIfMessageMustNotHideIt(t);
            return value.getClass().getSimpleName() + " (toString() threw " + t.getClass().getSimpleName() + ")";
        }
    }

    /**
     * Rethrows what must not become part of a failure message while student code ({@code toString()}, a
     * collection) is shown: security violations reported by Ares. Everything else, also an error of the virtual
     * machine, is shown as {@code (toString() threw ...)}.
     */
    private static void rethrowIfMessageMustNotHideIt(Throwable t) {
        if (unwrap(t) instanceof SecurityException e) {
            throw e;
        }
    }

    /**
     * @param value a decimal number
     * @return the number with {@link LevenshteinSettings#getDecimals()} decimals and a dot as separator; very
     *         large numbers and numbers that would round to 0 as in Java (e.g. {@code 1.0E300}, {@code 1.0E-5})
     */
    static String formatDecimal(double value) {
        int decimals = LevenshteinSettings.getDecimals();
        double magnitude = Math.abs(value);
        if (Double.isNaN(value) || Double.isInfinite(value) || magnitude >= 1e15
                || (magnitude != 0 && magnitude < 0.5 * Math.pow(10, -decimals))) {
            // too large for fixed decimals, or a value that would be shown as 0: Java's own representation
            return String.valueOf(value);
        }
        return String.format(Locale.ROOT, "%." + decimals + "f", value);
    }

    private static String describeElements(List<Object> elements, int size, int depth, boolean exact) {
        String shown = elements.stream().map(e -> describeValue(e, depth + 1, exact)).collect(Collectors.joining(", "));
        String more = size > elements.size() ? ", " + ELLIPSIS + " (+" + (size - elements.size()) + ")" : "";
        return "[" + shown + more + "]";
    }

    private static String cut(String text, int maxLength) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength) + ELLIPSIS;
    }
}
