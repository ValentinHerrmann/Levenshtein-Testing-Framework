package io.github.valentinherrmann.levenshtein;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.valentinherrmann.levenshtein.fixtures.CallFixtures;
import io.github.valentinherrmann.levenshtein.fixtures.RobustnessFixtures;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * The shared helpers for calls of student code: argument checks, snapshots, copies and failure messages.
 */
class InvocationsTest {

    @BeforeEach
    void english() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
    }

    @AfterEach
    void resetSettings() {
        LevenshteinSettings.reset();
    }

    @Test
    void criticalThrowablesAreRethrown() {
        AssertionError assertion = new AssertionError("a");
        SecurityException security = new SecurityException("s");
        assertThatThrownBy(() -> Invocations.rethrowIfCritical(assertion)).isSameAs(assertion);
        assertThatThrownBy(() -> Invocations.rethrowIfCritical(security)).isSameAs(security);
        // errors of the virtual machine come from the student code and are reported like exceptions
        assertThatCode(() -> Invocations.rethrowIfCritical(new OutOfMemoryError("m"))).doesNotThrowAnyException();
        assertThatCode(() -> Invocations.rethrowIfCritical(new StackOverflowError())).doesNotThrowAnyException();
        assertThatCode(() -> Invocations.rethrowIfCritical(new InternalError())).doesNotThrowAnyException();
        assertThatCode(() -> Invocations.rethrowIfCritical(new IllegalStateException())).doesNotThrowAnyException();
        assertThatCode(() -> Invocations.rethrowIfCritical(new Exception())).doesNotThrowAnyException();
    }

    @Test
    void unwrapFollowsTheWrappersOfOtherThreads() {
        IllegalStateException cause = new IllegalStateException("boom", new SecurityException("inner"));
        assertThat(Invocations.unwrap(cause)).isSameAs(cause); // only the two wrapper types are unwrapped
        assertThat(Invocations.unwrap(new ExecutionException(cause))).isSameAs(cause);
        assertThat(Invocations.unwrap(new CompletionException(cause))).isSameAs(cause);
        assertThat(Invocations.unwrap(new ExecutionException(new CompletionException(new ExecutionException(cause)))))
                .isSameAs(cause);
        Throwable ownWrapper = new RobustnessFixtures.TaskFailed().initCause(cause);
        assertThat(Invocations.unwrap(ownWrapper)).isSameAs(cause);
        assertThat(Invocations.unwrap(null)).isNull();
    }

    @Test
    void unwrapEndsForAWrapperWithoutCauseAndForACircle() {
        ExecutionException empty = new ExecutionException(null);
        assertThat(Invocations.unwrap(empty)).isSameAs(empty);
        assertThat(Invocations.unwrap(new CompletionException(empty))).isSameAs(empty);
        RobustnessFixtures.TaskFailed a = new RobustnessFixtures.TaskFailed();
        RobustnessFixtures.TaskFailed b = new RobustnessFixtures.TaskFailed();
        a.initCause(b);
        b.initCause(a);
        assertThat(Invocations.unwrap(a)).isIn(a, b);
        assertThat(Invocations.describe(a)).isEqualTo("TaskFailed");
        assertThat(Invocations.describe(new ExecutionException(a))).isEqualTo("ExecutionException: TaskFailed");
    }

    @Test
    @Timeout(10)
    void causesThatNeverEndAreCut() {
        RobustnessFixtures.EndlessCause endless = new RobustnessFixtures.EndlessCause();
        assertThat(Invocations.unwrap(endless)).isInstanceOf(RobustnessFixtures.EndlessCause.class);
        assertThat(Invocations.describe(endless)).isEqualTo("EndlessCause");
        assertThat(Invocations.describe(new ExecutionException(endless))).isEqualTo("ExecutionException: EndlessCause");
        assertThat(Invocations.findExpected(ExecutionException.class, endless)).isSameAs(endless);
        assertThat(Invocations.findExpected(IllegalStateException.class, endless)).isNull();
        assertThat(Failure.isResourceError(endless)).isFalse();
        assertThat(Invocations.describe(new RobustnessFixtures.EndlessInitializerError()))
                .startsWith("EndlessInitializerError: ExecutionException: ").hasSizeLessThan(200);
    }

    @Test
    void wrappersAreFollowedUpToALimit() {
        IllegalStateException cause = new IllegalStateException("boom");
        Throwable atLimit = cause;
        for (int i = 0; i < 100; i++) {
            atLimit = new ExecutionException(null, atLimit);
        }
        assertThat(Invocations.unwrap(atLimit)).isSameAs(cause);
        assertThat(Invocations.unwrap(new ExecutionException(null, atLimit))).isInstanceOf(ExecutionException.class);
    }

    @Test
    @Timeout(10)
    void causeThatCannotBeReadCountsAsNone() {
        RobustnessFixtures.BrokenCause broken =
                new RobustnessFixtures.BrokenCause(() -> new UnsupportedOperationException("no cause"));
        assertThat(Invocations.unwrap(broken)).isSameAs(broken);
        assertThat(Invocations.describe(broken)).isEqualTo("BrokenCause: own text");
        assertThat(Failure.isResourceError(broken)).isFalse();
        assertThat(Failure.of("f()").thrown(broken).message()).endsWith("BrokenCause: own text");
        RobustnessFixtures.BrokenCauseAgain again = new RobustnessFixtures.BrokenCauseAgain();
        assertThat(Invocations.unwrap(again)).isSameAs(again);
        assertThat(Invocations.describe(again)).isEqualTo("BrokenCauseAgain");
    }

    @Test
    void securityViolationWhileReadingACauseIsNotHidden() {
        SecurityException security = new SecurityException("forbidden by the sandbox");
        for (RuntimeException thrown : List.of(security, new CompletionException(security))) {
            RobustnessFixtures.BrokenCause broken = new RobustnessFixtures.BrokenCause(() -> thrown);
            assertThatThrownBy(() -> Invocations.unwrap(broken)).isSameAs(security);
            assertThatThrownBy(() -> Invocations.describe(broken)).isSameAs(security);
        }
        // also the cause of any other exception, which is read for the hint
        assertThatThrownBy(() -> Failure.of("f()").thrown(new RobustnessFixtures.ForbiddenCause()))
                .isExactlyInstanceOf(SecurityException.class).hasMessage("forbidden by the sandbox");
    }

    @Test
    void criticalThrowablesOfOtherThreadsAreRethrownWithoutTheirWrapper() {
        AssertionError assertion = new AssertionError("a");
        SecurityException security = new SecurityException("s");
        assertThatThrownBy(() -> Invocations.rethrowIfCritical(new ExecutionException(assertion))).isSameAs(assertion);
        assertThatThrownBy(() -> Invocations.rethrowIfCritical(new CompletionException(security))).isSameAs(security);
        assertThatThrownBy(() -> Invocations.rethrowIfCritical(new ExecutionException(new CompletionException(security))))
                .isSameAs(security);
        assertThatCode(() -> Invocations.rethrowIfCritical(new ExecutionException(new StackOverflowError())))
                .doesNotThrowAnyException();
        assertThatCode(() -> Invocations.rethrowIfCritical(new ExecutionException(new IllegalStateException())))
                .doesNotThrowAnyException();
        assertThatCode(() -> Invocations.rethrowIfCritical(new ExecutionException(null))).doesNotThrowAnyException();
    }

    @Test
    void theMessageOfAresIsShownWhateverWrapsItsException() {
        SecurityException blocked = RobustnessFixtures.blocked();
        for (Throwable t : List.of(blocked, new ExecutionException(blocked), new RuntimeException(blocked),
                new RuntimeException(new ExecutionException(blocked)), new RobustnessFixtures.ImportFailed(blocked),
                new ExceptionInInitializerError(blocked), new ExecutionException(new ExceptionInInitializerError(blocked)),
                new SecurityException(blocked), new AssertionError("wrapped", blocked), new Error(blocked),
                new RobustnessFixtures.OwnSecurityException().initCause(blocked),
                new RobustnessFixtures.CauseThrows(() -> new IllegalStateException(blocked)))) {
            String name = t.toString();
            assertThat(Invocations.unwrap(t)).as(name).isSameAs(blocked);
            assertThatThrownBy(() -> Invocations.rethrowIfCritical(t)).as(name).isSameAs(blocked);
            for (Class<? extends Throwable> expected : List.of(Throwable.class, RuntimeException.class, Error.class,
                    ExecutionException.class, RobustnessFixtures.ImportFailed.class, IllegalStateException.class)) {
                assertThat(Invocations.findExpected(expected, t)).as(name).isNull();
            }
        }
        // an own subclass of SecurityException is an ordinary exception of the student, too
        Throwable denied = new RobustnessFixtures.OwnSecurityException().initCause(blocked);
        assertThat(Invocations.findExpected(RobustnessFixtures.OwnSecurityException.class, denied)).isNull();
        // asked for exactly that kind, it is the expected outcome, as in the same thread
        assertThat(Invocations.findExpected(SecurityException.class, new ExecutionException(blocked))).isSameAs(blocked);
        assertThatThrownBy(() -> Invocations.describeValue(new Object() {
            @Override public String toString() { throw new RuntimeException(blocked); }
        })).isSameAs(blocked);
    }

    @Test
    void ownSecurityExceptionAsCauseIsAnOrdinaryException() {
        SecurityException own = new SecurityException("wrong password");
        SecurityException withoutTrace = new SecurityException("wrong password");
        withoutTrace.setStackTrace(new StackTraceElement[0]);
        for (SecurityException cause : List.of(own, withoutTrace, new RobustnessFixtures.OwnSecurityException())) {
            for (Throwable t : List.of(new IllegalStateException(cause), new RobustnessFixtures.ImportFailed(cause),
                    new ExceptionInInitializerError(cause), new Exception(new ExecutionException(cause)),
                    new RobustnessFixtures.CauseThrows(() -> cause))) {
                assertThat(Invocations.unwrap(t)).isSameAs(t);
                assertThatCode(() -> Invocations.rethrowIfCritical(t)).doesNotThrowAnyException();
                assertThat((Throwable) Invocations.findExpected(t.getClass(), t)).isSameAs(t);
                assertThat(Invocations.findExpected(Throwable.class, t)).isSameAs(t);
            }
        }
        // an exception of Ares that blocks nothing, e.g. a failed check, is no blocked operation either
        IllegalStateException other = new IllegalStateException("other");
        other.setStackTrace(RobustnessFixtures.blocked().getStackTrace());
        IllegalStateException t = new IllegalStateException(other);
        assertThat(Invocations.unwrap(t)).isSameAs(t);
        // the other critical causes are only looked for in the wrappers of other threads
        RuntimeException assertion = new RuntimeException(new AssertionError("a"));
        assertThatCode(() -> Invocations.rethrowIfCritical(assertion)).doesNotThrowAnyException();
        assertThat(Invocations.findExpected(RuntimeException.class, assertion)).isSameAs(assertion);
    }

    @Test
    @Timeout(10)
    void theSearchForTheExceptionOfAresEnds() {
        Exception a = new Exception("a");
        Exception b = new Exception("b", a);
        a.initCause(b);
        assertThat(Invocations.unwrap(a)).isSameAs(a);
        // getCause() throws the exception itself, or a new one each time
        RobustnessFixtures.CauseThrows[] self = new RobustnessFixtures.CauseThrows[1];
        self[0] = new RobustnessFixtures.CauseThrows(() -> self[0]);
        assertThat(Invocations.unwrap(self[0])).isSameAs(self[0]);
        assertThat(Invocations.findExpected(RuntimeException.class, self[0])).isSameAs(self[0]);

        SecurityException blocked = RobustnessFixtures.blocked();
        Throwable atLimit = blocked;
        for (int i = 1; i < 100; i++) {
            atLimit = new RuntimeException("level " + i, atLimit);
        }
        assertThat(Invocations.unwrap(atLimit)).isSameAs(blocked);
    }

    @Test
    void textThatTheJvmKeepsOfAFailedInitialisation() {
        SecurityException blocked = RobustnessFixtures.blocked();
        ExceptionInInitializerError kept = new ExceptionInInitializerError(
                "Exception java.lang.SecurityException: a [in thread \"b\"]\nc [in thread \"main\"]");
        NoClassDefFoundError later = new NoClassDefFoundError("Could not initialize class A");
        later.initCause(kept);
        assertThat(Invocations.unwrap(later)).isSameAs(later); // an own SecurityException of the student
        kept.setStackTrace(blocked.getStackTrace());
        assertThat(Invocations.unwrap(later)).isExactlyInstanceOf(SecurityException.class)
                .hasMessage("a [in thread \"b\"]\nc")
                .satisfies(t -> assertThat(t.getStackTrace()).isEqualTo(blocked.getStackTrace()));
        ExceptionInInitializerError cut = new ExceptionInInitializerError("Exception java.lang.SecurityException: very lo");
        cut.setStackTrace(blocked.getStackTrace());
        assertThat(Invocations.unwrap(cut)).isExactlyInstanceOf(SecurityException.class).hasMessage("very lo");
        ExceptionInInitializerError other = new ExceptionInInitializerError(
                "Exception java.lang.IllegalStateException: a [in thread \"main\"]");
        other.setStackTrace(blocked.getStackTrace());
        assertThat(Invocations.unwrap(other)).isSameAs(other);
    }

    @Test
    void describeShowsTheExceptionInsideAWrapperOfAnotherThread() {
        IllegalStateException cause = new IllegalStateException("boom");
        assertThat(Invocations.describe(new ExecutionException(cause)))
                .isEqualTo("ExecutionException: IllegalStateException: boom");
        assertThat(Invocations.describe(new ExecutionException(new CompletionException(cause))))
                .isEqualTo("ExecutionException: IllegalStateException: boom");
        assertThat(Invocations.describe(new CompletionException(new StackOverflowError())))
                .isEqualTo("CompletionException: StackOverflowError");
        assertThat(Invocations.describe(new ExecutionException(null, cause)))
                .isEqualTo("ExecutionException: IllegalStateException: boom");
        // a text of the student is kept
        assertThat(Invocations.describe(new ExecutionException("no result", cause)))
                .isEqualTo("ExecutionException: no result");
        assertThat(Invocations.describe(new CompletionException("java.lang.IllegalStateException in song 7", cause)))
                .isEqualTo("CompletionException: java.lang.IllegalStateException in song 7");
        // also inside another wrapper, whose default message repeats it
        CompletionException song = new CompletionException("song 7 failed", cause);
        assertThat(Invocations.describe(new ExecutionException(song)))
                .isEqualTo("ExecutionException: CompletionException: song 7 failed");
        assertThat(Invocations.describe(new ExecutionException(new ExecutionException(song))))
                .isEqualTo("ExecutionException: CompletionException: song 7 failed");
        assertThat(Invocations.describe(new CompletionException(song))).isEqualTo("CompletionException: song 7 failed");
        assertThat(Invocations.describe(new ExecutionException(" ", cause)))
                .isEqualTo("ExecutionException: IllegalStateException: boom");
        assertThat(Invocations.describe(new ExecutionException(new IllegalStateException("x".repeat(5000)))))
                .startsWith("ExecutionException: IllegalStateException: xxx").endsWith("x…");
        // without a cause: as before
        assertThat(Invocations.describe(new ExecutionException(null))).isEqualTo("ExecutionException");
        assertThat(Invocations.describe(new CompletionException("alone", null))).isEqualTo("CompletionException: alone");
    }

    @Test
    void securityViolationOfAnotherThreadIsNotHiddenByAMessage() {
        assertThatThrownBy(() -> Invocations.describeValue(new RobustnessFixtures.ForbiddenToStringInPool()))
                .isExactlyInstanceOf(SecurityException.class)
                .hasMessage("forbidden by the sandbox");
    }

    @Test
    void describeThrowables() {
        assertThat(Invocations.describe(null)).isEqualTo("<none>");
        assertThat(Invocations.describe(new IllegalArgumentException("year < 0"))).isEqualTo("IllegalArgumentException: year < 0");
        assertThat(Invocations.describe(new IllegalArgumentException(" "))).isEqualTo("IllegalArgumentException");
        assertThat(Invocations.describe(new ExceptionInInitializerError(new IllegalStateException("static"))))
                .isEqualTo("ExceptionInInitializerError: IllegalStateException: static");
        assertThat(Invocations.describe(new ClassCastException("class a.A cannot be cast to class a.B"
                + " (a.A and a.B are in unnamed module of loader 'app')")))
                .isEqualTo("ClassCastException: class a.A cannot be cast to class a.B");
        // a subclass generated for a mock or override is shown as the student's class
        assertThat(Invocations.describe(new ClassCastException("class a.Forward$ByteBuddy$WrnzYUgR cannot be cast to class"
                + " a.Player (a.Forward$ByteBuddy$WrnzYUgR and a.Player are in unnamed module of loader 'app')")))
                .isEqualTo("ClassCastException: class a.Forward cannot be cast to class a.Player");
        // a failure of the framework raised inside student code shows only its text
        assertThat(Invocations.describe(new AssertionError("Method m in class C is abstract")))
                .isEqualTo("Method m in class C is abstract");
    }

    @Test
    void copyArraysCopiesNestedArraysUpToTheMaximumDepth() {
        int[] primitive = {1, 2};
        int[][] nested = {{3}};
        Object[] level1 = {new Object[]{new Object[]{new int[]{4}}}}; // levels 1 to 4
        String text = "kept";
        Object[] copy = Invocations.copyArrays(new Object[]{primitive, nested, level1, text, null});

        assertThat(copy[0]).isNotSameAs(primitive).isEqualTo(primitive);
        assertThat(copy[1]).isNotSameAs(nested);
        assertThat(((int[][]) copy[1])[0]).isNotSameAs(nested[0]).containsExactly(3);
        assertThat(copy[3]).isSameAs(text);
        assertThat(copy[4]).isNull();

        Object[] c1 = (Object[]) copy[2];
        Object[] c2 = (Object[]) c1[0];
        Object[] c3 = (Object[]) c2[0];
        Object[] o2 = (Object[]) level1[0];
        Object[] o3 = (Object[]) o2[0];
        assertThat(c1).isNotSameAs(level1);
        assertThat(c2).isNotSameAs(o2);
        assertThat(c3).isNotSameAs(o3);
        assertThat(c3[0]).isSameAs(o3[0]); // beyond the maximum depth: kept as it is

        // a change of the original does not change the copy
        primitive[0] = 9;
        nested[0][0] = 9;
        assertThat((int[]) copy[0]).containsExactly(1, 2);
        assertThat(((int[][]) copy[1])[0]).containsExactly(3);
    }

    @Test
    void copyArraysEndsForAnArrayThatContainsItself() {
        Object[] self = new Object[1];
        self[0] = self;
        Object[] copy = (Object[]) Invocations.copyArrays(new Object[]{self})[0];
        assertThat(copy).isNotSameAs(self);
    }

    @Test
    void arrayArgumentChecks() {
        Class<?>[] types = {int.class, String[].class};
        assertThatThrownBy(() -> Invocations.checkArguments(types, new Object[]{1, "a"}, "m(int, String[])"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("m(int, String[]) expects an array of type String[] as argument 2, but got \"a\" (String).");
        assertThat(Invocations.checkArguments(types, new Object[]{1, null}, "m")).containsExactly(1, null);
        String[] names = {"a"};
        assertThat(Invocations.checkArguments(types, new Object[]{1, names}, "m")).containsExactly(1, names);
    }

    @Test
    void hintOnlyForObjectArrays() {
        assertThatThrownBy(() -> Invocations.checkArguments(new Class<?>[]{int[].class}, new Object[0], "m"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("(Object) array");
        assertThatThrownBy(() -> Invocations.checkArguments(new Class<?>[]{int.class}, new Object[0], "m"))
                .hasMessageNotContaining("(Object) array");
        assertThatThrownBy(() -> Invocations.checkArguments(new Class<?>[]{Integer[].class}, new Object[0], "m"))
                .hasMessageContaining("(Object) array");
    }

    @Test
    void numericArgumentsAreConvertedOnlyWhenNeeded() {
        Object[] args = Invocations.checkArguments(new Class<?>[]{long.class, double.class, int.class, String.class, Object.class},
                new Object[]{3, 'A', 'B', "7", 5}, "m");
        assertThat(args).containsExactly(3L, 65.0, 66, "7", 5);
        assertThat(args[0]).isInstanceOf(Long.class);
        assertThat(args[4]).isInstanceOf(Integer.class);
        // a value that is no number is left to Ares
        assertThat(Invocations.checkArguments(new Class<?>[]{int.class}, new Object[]{"x"}, "m")).containsExactly("x");
        assertThat(Invocations.checkArguments(new Class<?>[]{String.class}, new Object[]{5}, "m")).containsExactly(5);
        // the arguments passed are not changed
        Object[] passed = {3};
        Invocations.checkArguments(new Class<?>[]{long.class}, passed, "m");
        assertThat(passed).containsExactly(3);
    }

    @Test
    void nullArgumentsAreNormalised() {
        assertThat(Invocations.normalizeNull(new Class<?>[]{String.class}, null)).containsExactly((Object) null);
        assertThat(Invocations.normalizeNull(new Class<?>[0], null)).isEmpty();
        assertThat(Invocations.normalizeNull(new Class<?>[]{int.class, int.class}, null)).isEmpty();
        Object[] args = {1};
        assertThat(Invocations.normalizeNull(new Class<?>[]{int.class}, args)).isSameAs(args);
    }

    @Test
    void snapshotKeepsArraysAndJdkCollectionsAsPassed() {
        int[] values = {3, 1, 2};
        List<Integer> list = new ArrayList<>(List.of(1, 2));
        CallFixtures.StudentCollection own = new CallFixtures.StudentCollection(new ArrayList<>(List.of(4)));
        Object[] shown = Invocations.snapshotArguments(new Object[]{values, list, own, "text", null});
        values[0] = 9;
        list.clear();
        assertThat(shown[0]).isEqualTo(new Invocations.Snapshot(List.of(3, 1, 2), 3));
        assertThat(shown[1]).isEqualTo(new Invocations.Snapshot(List.of(1, 2), 2));
        assertThat(shown[2]).isSameAs(own); // not iterated before the call
        assertThat(own.iterations).isZero();
        assertThat(shown[3]).isEqualTo("text");
        assertThat(shown[4]).isNull();
        assertThat(Invocations.describeArguments(shown)).isEqualTo("[3, 1, 2], [1, 2], [4], \"text\", null");
    }

    @Test
    void snapshotKeepsTheTextOfBuildersAsPassed() {
        StringBuilder builder = new StringBuilder("ab");
        StringBuffer buffer = new StringBuffer("cd");
        StringBuilder nested = new StringBuilder("ef");
        RobustnessFixtures.BrokenText own = new RobustnessFixtures.BrokenText();
        Object[] deepest = {new Object[]{new Object[]{nested}}}; // shown at the maximum depth
        Object[] shown = Invocations.snapshotArguments(new Object[]{builder, buffer, deepest, own});
        builder.append("!");
        buffer.setLength(0);
        nested.reverse();
        assertThat(shown[3]).isSameAs(own); // code of the student does not run before the call
        assertThat(Invocations.describeArguments(new Object[]{shown[0], shown[1], shown[2]}))
                .isEqualTo("\"ab\", \"cd\", [[[\"ef\"]]]");
    }

    @Test
    void snapshotOfALongBuilderKeepsWhatIsShown() {
        String exact = "x".repeat(Invocations.MAX_VALUE_LENGTH);
        Object[] shown = Invocations.snapshotArguments(
                new Object[]{new StringBuilder(exact), new StringBuilder(exact + "y".repeat(5000))});
        assertThat(shown[0]).isEqualTo(exact);
        assertThat(shown[1]).isEqualTo(exact + "y");
        assertThat(Invocations.describeArguments(shown)).isEqualTo("\"" + exact + "\", \"" + exact + "…\"");
    }

    @Test
    void sameContentComparesTextsAndArraysByContent() {
        StringBuilder ab = new StringBuilder("ab");
        assertThat(Invocations.sameContent(ab, new StringBuilder("ab"))).isTrue();
        assertThat(Invocations.sameContent(ab, new StringBuffer("ab"))).isTrue();
        assertThat(Invocations.sameContent(ab, "ab")).isTrue();
        assertThat(Invocations.sameContent("ab", ab)).isTrue();
        assertThat(Invocations.sameContent(ab, new StringBuilder("abc"))).isFalse();
        assertThat(Invocations.sameContent(ab, null)).isFalse();
        assertThat(Invocations.sameContent(null, null)).isTrue();
        assertThat(Invocations.sameContent(new int[]{1}, new int[]{1})).isTrue();
        assertThat(Invocations.sameContent(new Integer[]{1}, new int[]{1})).isFalse();
        Object[] one = {new StringBuilder[]{ab}, 1, null};
        assertThat(Invocations.sameContent(one, new Object[]{new StringBuilder[]{new StringBuilder("ab")}, 1, null})).isTrue();
        assertThat(Invocations.sameContent(one, new Object[]{new StringBuilder[]{new StringBuilder("x")}, 1, null})).isFalse();
        assertThat(Invocations.sameContent(one, new Object[]{new StringBuilder[]{ab}, 1})).isFalse();
        // an array that contains itself: the same object is equal, two different ones end like deepEquals
        Object[] self = new Object[1];
        self[0] = self;
        Object[] other = new Object[1];
        other[0] = other;
        assertThat(Invocations.sameContent(self, self)).isTrue();
        assertThat(Invocations.sameContent(self, self.clone())).isTrue();
        assertThatThrownBy(() -> java.util.Objects.deepEquals(self, other)).isInstanceOf(StackOverflowError.class);
        assertThatThrownBy(() -> Invocations.sameContent(self, other)).isInstanceOf(StackOverflowError.class);
        // collections and text classes of the student decide with their own equals
        assertThat(Invocations.sameContent(List.of(ab), List.of(new StringBuilder("ab")))).isFalse();
        RobustnessFixtures.StubText stub = new RobustnessFixtures.StubText();
        assertThat(Invocations.sameContent(stub, stub)).isTrue();
        assertThat(Invocations.sameContent(stub, new RobustnessFixtures.StubText())).isFalse();
        assertThat(Invocations.sameContent(stub, "stub")).isFalse();
    }

    @Test
    void everyTextIsShownInQuotes() {
        assertThat(Invocations.describeValue(new StringBuilder())).isEqualTo("\"\"");
        assertThat(Invocations.describeValue(new StringBuilder("ab"))).isEqualTo("\"ab\"");
        assertThat(Invocations.describeValue(new StringBuffer("ab"))).isEqualTo("\"ab\"");
        assertThat(Invocations.describeValue(java.nio.CharBuffer.wrap("ab"))).isEqualTo("\"ab\"");
        assertThat(Invocations.describeValue(List.of(new StringBuilder("ab")))).isEqualTo("[\"ab\"]");
        assertThat(Invocations.describeValue(new RobustnessFixtures.StubText())).isEqualTo("\"stub\"");
        String exact = "x".repeat(Invocations.MAX_VALUE_LENGTH);
        assertThat(Invocations.describeValue(new StringBuilder(exact + "y"))).isEqualTo("\"" + exact + "…\"");
        // only toString() of a class of the student runs, and it may fail
        assertThat(Invocations.describeValue(new RobustnessFixtures.BrokenText()))
                .isEqualTo("BrokenText (toString() threw IllegalStateException)");
    }

    @Test
    void snapshotOfLongCollectionKeepsTheFirstElementsAndTheSize() {
        List<Integer> values = new ArrayList<>(java.util.stream.IntStream.range(0, 25).boxed().toList());
        Invocations.Snapshot s = (Invocations.Snapshot) Invocations.snapshotArguments(new Object[]{values})[0];
        assertThat(s.head()).hasSize(Invocations.MAX_ELEMENTS);
        assertThat(s.size()).isEqualTo(25);
    }

    @Test
    void snapshotOfNestedValuesEndsAtTheMaximumDepth() {
        Object[] inner = {new int[]{1}};
        Object[] value = {List.of((Object) inner)}; // array, list, array, array
        Invocations.Snapshot s0 = (Invocations.Snapshot) Invocations.snapshotArguments(new Object[]{value})[0];
        Invocations.Snapshot s1 = (Invocations.Snapshot) s0.head().get(0);
        Invocations.Snapshot s2 = (Invocations.Snapshot) s1.head().get(0);
        assertThat(s2.head().get(0)).isInstanceOf(int[].class); // kept as it is
        assertThat(Invocations.describeArguments(new Object[]{s0})).isEqualTo("[[[[…]]]]");

        Object[] self = new Object[1];
        self[0] = self;
        assertThat(Invocations.describeArguments(Invocations.snapshotArguments(new Object[]{self}))).isEqualTo("[[[[…]]]]");
    }

    @Test
    void snapshotOfAFailingCollectionKeepsTheCollection() {
        CallFixtures.BrokenCollection broken = new CallFixtures.BrokenCollection(new IllegalStateException("no"));
        java.util.Collection<Integer> failing = java.util.Collections.unmodifiableCollection(broken);
        assertThat(Invocations.snapshotArguments(new Object[]{failing})[0]).isSameAs(failing);
    }

    @Test
    void containersBeyondTheMaximumDepthAreShortened() {
        assertThat(Invocations.describeValue(new int[][][][]{{{{1}}}})).isEqualTo("[[[[…]]]]");
        assertThat(Invocations.describeValue(List.of(List.of(List.of(List.of(1)))))).isEqualTo("[[[[…]]]]");
        assertThat(Invocations.describeValue(new Object[]{new Object[]{new Object[]{new Invocations.Snapshot(List.of(1), 1)}}}))
                .isEqualTo("[[[[…]]]]");
        assertThat(Invocations.describeValue(new Object[]{new Object[]{new Object[]{"deep", 'c', 3}}}))
                .isEqualTo("[[[\"deep\", 'c', 3]]]");
    }

    @Test
    void valuesAreCutAfterTheMaximumLength() {
        String exact = "x".repeat(Invocations.MAX_VALUE_LENGTH);
        assertThat(Invocations.describeValue(exact)).isEqualTo("\"" + exact + "\"");
        assertThat(Invocations.describeValue(exact + "y")).isEqualTo("\"" + exact + "…\"");
    }

    @Test
    void failingCollectionIsShownWithItsToString() {
        assertThat(Invocations.describeValue(new CallFixtures.BrokenCollection(new IllegalStateException("no"))))
                .isEqualTo("broken collection");
        CallFixtures.BrokenCollection forbidden = new CallFixtures.BrokenCollection(new SecurityException("sandbox"));
        assertThatThrownBy(() -> Invocations.describeValue(forbidden))
                .isInstanceOf(SecurityException.class)
                .hasMessage("sandbox");
    }

    @Test
    void failingToStringIsShownReadablyAlsoForAnErrorOfTheVirtualMachine() {
        assertThat(Invocations.describeValue(new CallFixtures.FailingToString()))
                .isEqualTo("FailingToString (toString() threw IllegalStateException)");
        assertThat(Invocations.describeValue(new CallFixtures.FatalToString()))
                .isEqualTo("FatalToString (toString() threw OutOfMemoryError)");
    }

    @Test
    void argumentsOfNullAreShownAsNull() {
        assertThat(Invocations.describeArguments(null)).isEqualTo("null");
    }

    @Test
    void contextIsPutInFront() {
        assertThat(Invocations.withContext(null, "failed")).isEqualTo("failed");
        assertThat(Invocations.withContext(() -> "  case 1 ", "failed")).isEqualTo("case 1\nfailed");
        assertThat(Invocations.withContext(() -> null, "failed")).isEqualTo("failed");
        assertThat(Invocations.withContext(() -> { throw new IllegalStateException(); }, "failed")).isEqualTo("failed");
    }

    /** #76 */
    @Test
    void copyContentCopiesArraysAndTheTextsInThem() {
        int[] numbers = {1, 2};
        StringBuilder builder = new StringBuilder("ab");
        StringBuffer buffer = new StringBuffer("cd");
        List<Integer> list = new ArrayList<>(List.of(1));
        Object[] value = {numbers, new StringBuilder[]{builder, null}, buffer, list, "text", 3};
        Object[] copy = (Object[]) Invocations.copyContent(value);
        assertThat(Invocations.sameContent(copy, value)).isTrue();
        assertThat(copy[1]).isInstanceOf(StringBuilder[].class); // the type is kept
        assertThat(copy[3]).isSameAs(list);
        numbers[0] = 7;
        builder.append('!');
        buffer.append('!');
        value[5] = 4;
        assertThat(Invocations.describeValue(copy)).isEqualTo("[[1, 2], [\"ab\", null], \"cd\", [1], \"text\", 3]");
        assertThat(Invocations.copyContent(null)).isNull();
        assertThat(Invocations.copyContent(list)).isSameAs(list);
        assertThat(Invocations.copyContent("text")).isEqualTo("text");
    }

    @Test
    void copyContentEndsForAnArrayThatContainsItself() {
        Object[] self = new Object[1];
        self[0] = self;
        Object[] copy = (Object[]) Invocations.copyContent(self);
        assertThat(copy).isNotSameAs(self);
        assertThat(Invocations.sameContent(copy, self)).isTrue();
    }
}
