package io.github.valentinherrmann.levenshtein;

import static io.github.valentinherrmann.levenshtein.WrapperProperty.Existence.DEVIATES;
import static io.github.valentinherrmann.levenshtein.WrapperProperty.Existence.EXACT;
import static io.github.valentinherrmann.levenshtein.WrapperProperty.Existence.UNCHECKED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.valentinherrmann.levenshtein.fixtures.RobustnessFixtures;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Student code must neither earn a pass it did not deserve nor lose or distort a result: expected exceptions,
 * lookups that fail, state carried from test to test, and student code that runs while a failure is reported.
 */
class RobustnessTest {

    static final String PKG = "io.github.valentinherrmann.levenshtein.fixtures";

    static class W<T> extends ClassWrapper<T> {
        W(String simpleName, String... modifiers) {
            super("RobustnessFixtures$" + simpleName, PKG, modifiers);
        }

        @Override
        public Object getObj(boolean forceNew) {
            return getObj(forceNew, null);
        }
    }

    @BeforeEach
    void english() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
    }

    @AfterEach
    void resetSettings() {
        LevenshteinSettings.reset();
    }

    private static W<Object> counter() {
        return new W<>("Counter", "public static");
    }

    /** {@code invokeExpectingException}: what Ares or the virtual machine reports is no expected supertype. */
    @Nested
    class ExpectedExceptions {

        private final W<Object> critical = new W<>("Critical", "public static");
        private final Object obj = new RobustnessFixtures.Critical();

        private MethodWrapper<Object, Void> method(String name) {
            return new MethodWrapper<>(critical, name, void.class, "public");
        }

        @Test
        void securityViolationIsNotAnExpectedSupertype() {
            List<Class<? extends Throwable>> supertypes =
                    List.of(RuntimeException.class, Exception.class, Throwable.class);
            for (Class<? extends Throwable> expected : supertypes) {
                assertThatThrownBy(() -> method("forbidden").invokeExpectingException(expected, obj))
                        .as(expected.getSimpleName())
                        .isExactlyInstanceOf(SecurityException.class).hasMessage("forbidden by the sandbox");
            }
            assertThat(method("forbidden").invokeExpectingException(SecurityException.class, obj))
                    .hasMessage("forbidden by the sandbox");
        }

        @Test
        void assertionFailureIsNotAnExpectedSupertype() {
            List<Class<? extends Throwable>> supertypes = List.of(Error.class, Throwable.class);
            for (Class<? extends Throwable> expected : supertypes) {
                assertThatThrownBy(() -> method("failAssertion").invokeExpectingException(expected, obj))
                        .as(expected.getSimpleName())
                        .isExactlyInstanceOf(AssertionError.class).hasMessage("checked by Ares");
            }
            assertThat(method("failAssertion").invokeExpectingException(AssertionError.class, obj))
                    .hasMessage("checked by Ares");
        }

        @Test
        void errorOfTheVirtualMachineIsNotAnExpectedSupertype() {
            assertThatThrownBy(() -> method("overflow").invokeExpectingException(Throwable.class, obj))
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessageContaining("Expected: Throwable is thrown")
                    .hasMessageContaining("Actual:   StackOverflowError");
            assertThatThrownBy(() -> method("outOfMemory").invokeExpectingException(Error.class, obj))
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessageContaining("Expected: Error is thrown")
                    .hasMessageContaining("Actual:   OutOfMemoryError: too much");
            // asked for exactly that kind, it is the expected outcome
            assertThat(method("overflow").invokeExpectingException(StackOverflowError.class, obj))
                    .isInstanceOf(StackOverflowError.class);
            assertThat(method("outOfMemory").invokeExpectingException(VirtualMachineError.class, obj))
                    .isInstanceOf(OutOfMemoryError.class);
        }

        @Test
        void ordinaryExceptionsStillMatchTheirSupertypes() {
            assertThat(method("boom").invokeExpectingException(RuntimeException.class, obj)).hasMessage("boom");
            assertThat(method("boom").invokeExpectingException(Throwable.class, obj))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> method("boom").invokeExpectingException(IllegalArgumentException.class, obj))
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessageContaining("Actual:   IllegalStateException: boom");
        }

        @Test
        void ownExceptionWithTheSameSimpleNameShowsTheFullNames() {
            assertThatThrownBy(() -> method("ownException")
                    .invokeExpectingException(java.lang.IllegalArgumentException.class, obj))
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessageContaining("Expected: java.lang.IllegalArgumentException is thrown")
                    .hasMessageContaining("Actual:   " + RobustnessFixtures.IllegalArgumentException.class.getName()
                            + ": own");
            // other simple names keep the short form
            assertThatThrownBy(() -> method("ownException").invokeExpectingException(IllegalStateException.class, obj))
                    .hasMessageContaining("Expected: IllegalStateException is thrown")
                    .hasMessageContaining("Actual:   IllegalArgumentException: own");
            ConstructorWrapper<Object> withSize =
                    new ConstructorWrapper<>(critical, new Class<?>[]{double.class}, "public");
            assertThatThrownBy(() -> withSize.invokeExpectingException(java.lang.IllegalArgumentException.class, 2.0))
                    .hasMessageContaining("Expected:    java.lang.IllegalArgumentException is thrown")
                    .hasMessageContaining("Actual:      " + RobustnessFixtures.IllegalArgumentException.class.getName()
                            + ": own 2.0");
        }

        @Test
        void constructorsFollowTheSameRule() {
            ConstructorWrapper<Object> withText =
                    new ConstructorWrapper<>(critical, new Class<?>[]{String.class}, "public");
            assertThatThrownBy(() -> withText.invokeExpectingException(RuntimeException.class, "x"))
                    .isExactlyInstanceOf(SecurityException.class).hasMessage("forbidden by the sandbox");
            assertThat(withText.invokeExpectingException(SecurityException.class, "x"))
                    .hasMessage("forbidden by the sandbox");
            ConstructorWrapper<Object> withDepth =
                    new ConstructorWrapper<>(critical, new Class<?>[]{int.class}, "public");
            assertThatThrownBy(() -> withDepth.invokeExpectingException(Throwable.class, 3))
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessageContaining("Expected:    Throwable is thrown")
                    .hasMessageContaining("Actual:      StackOverflowError");
            assertThat(withDepth.invokeExpectingException(StackOverflowError.class, 3))
                    .isInstanceOf(StackOverflowError.class);
        }

        private final W<Object> pooled = new W<>("Pooled", "public static");
        private final Object pool = new RobustnessFixtures.Pooled();

        private MethodWrapper<Object, Void> pooled(String name) {
            return new MethodWrapper<>(pooled, name, void.class, new Class<?>[]{Throwable.class}, "public");
        }

        @Test
        void criticalThrowableOfAnotherThreadIsNoExpectedException() {
            SecurityException security = new SecurityException("forbidden by the sandbox");
            AssertionError assertion = new AssertionError("checked by Ares");
            for (Throwable critical : List.of(security, assertion)) {
                for (Class<? extends Throwable> expected : List.of(ExecutionException.class, Exception.class,
                        Throwable.class, IllegalStateException.class)) {
                    assertThatThrownBy(() -> pooled("get").invokeExpectingException(expected, pool, critical))
                            .as(expected.getSimpleName()).isSameAs(critical);
                }
                for (Class<? extends Throwable> expected : List.of(CompletionException.class, RuntimeException.class)) {
                    assertThatThrownBy(() -> pooled("join").invokeExpectingException(expected, pool, critical))
                            .as(expected.getSimpleName()).isSameAs(critical);
                }
            }
            // asked for exactly that kind, it is the expected outcome
            assertThat(pooled("get").invokeExpectingException(SecurityException.class, pool, security)).isSameAs(security);
            assertThat(pooled("join").invokeExpectingException(AssertionError.class, pool, assertion)).isSameAs(assertion);
        }

        @Test
        void errorOfTheVirtualMachineInAnotherThreadIsNoExpectedWrapper() {
            StackOverflowError overflow = new StackOverflowError();
            for (Class<? extends Throwable> expected : List.of(ExecutionException.class, Exception.class)) {
                assertThatThrownBy(() -> pooled("get").invokeExpectingException(expected, pool, overflow))
                        .isExactlyInstanceOf(AssertionError.class)
                        .hasMessage("""
                                Method:   get(Throwable)
                                Input:    java.lang.StackOverflowError
                                Expected: %s is thrown
                                Actual:   ExecutionException: StackOverflowError
                                Hint: a StackOverflowError usually means endless recursion (a method keeps calling itself)."""
                                .formatted(expected.getSimpleName()));
            }
            assertThat(pooled("get").invokeExpectingException(StackOverflowError.class, pool, overflow)).isSameAs(overflow);
        }

        @Test
        void exceptionOfAnotherThreadIsAcceptedInsideItsWrapper() {
            IllegalStateException boom = new IllegalStateException("boom");
            assertThat(pooled("get").invokeExpectingException(IllegalStateException.class, pool, boom)).isSameAs(boom);
            assertThat(pooled("get").invokeExpectingException(RuntimeException.class, pool, boom)).isSameAs(boom);
            assertThat(pooled("get").invokeExpectingException(IllegalStateException.class, pool, new CompletionException(boom)))
                    .isSameAs(boom);
            assertThatThrownBy(() -> pooled("get").invokeExpectingException(java.lang.IllegalArgumentException.class, pool, boom))
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessageContaining("Expected: IllegalArgumentException is thrown\n")
                    .hasMessageContaining("Actual:   ExecutionException: IllegalStateException: boom");
            // the wrapper itself, and any supertype of it, is still returned as thrown (docs: the strict check)
            assertThat(pooled("get").invokeExpectingException(ExecutionException.class, pool, boom)).hasCause(boom);
            assertThat(pooled("get").invokeExpectingException(Exception.class, pool, boom))
                    .isExactlyInstanceOf(ExecutionException.class);
            assertThat(pooled("join").invokeExpectingException(CompletionException.class, pool, boom)).hasCause(boom);
            assertThat(pooled("get").invokeExpectingException(ExecutionException.class, pool, (Object) null)).hasNoCause();
            // every level counts, but not if it contains a security violation
            CompletionException outer = new CompletionException(new ExecutionException(boom));
            assertThat(pooled("rethrow").invokeExpectingException(ExecutionException.class, pool, outer))
                    .isSameAs(outer.getCause());
            SecurityException security = new SecurityException("forbidden by the sandbox");
            assertThatThrownBy(() -> pooled("rethrow").invokeExpectingException(ExecutionException.class, pool,
                    new CompletionException(new ExecutionException(security)))).isSameAs(security);
            // another wrapper than ExecutionException and CompletionException is not looked into
            assertThatThrownBy(() -> pooled("rethrow").invokeExpectingException(IllegalStateException.class, pool,
                    new RuntimeException(boom))).isExactlyInstanceOf(AssertionError.class);
        }

        @Test
        void blockedOperationIsNoExpectedExceptionWhateverWrapsIt() {
            SecurityException blocked = RobustnessFixtures.blocked();
            RuntimeException wrapped = new RuntimeException(new ExecutionException(blocked));
            for (Class<? extends Throwable> expected : List.of(RuntimeException.class, Throwable.class,
                    ExecutionException.class, SecurityException.class)) {
                assertThatThrownBy(() -> pooled("rethrow").invokeExpectingException(expected, pool, wrapped))
                        .as(expected.getSimpleName()).isSameAs(blocked);
            }
            assertThatThrownBy(() -> pooled("rethrow").invokeOnSpecificObject(pool, wrapped)).isSameAs(blocked);
            ConstructorWrapper<Object> ctor = new ConstructorWrapper<>(pooled, new Class<?>[]{Throwable.class}, "public");
            assertThatThrownBy(() -> ctor.invoke(wrapped)).isSameAs(blocked);
            assertThatThrownBy(() -> ctor.invokeExpectingException(Exception.class, wrapped)).isSameAs(blocked);
        }

        @Test
        void ownSecurityExceptionAsCauseOfAnExpectedExceptionIsAccepted() {
            RobustnessFixtures.ImportFailed own =
                    new RobustnessFixtures.ImportFailed(new SecurityException("wrong password"));
            for (Class<? extends Throwable> expected : List.of(RobustnessFixtures.ImportFailed.class,
                    RuntimeException.class, Throwable.class)) {
                assertThat((Throwable) pooled("rethrow").invokeExpectingException(expected, pool, own)).isSameAs(own);
            }
            assertThatThrownBy(() -> pooled("rethrow").invokeOnSpecificObject(pool, own))
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessageEndingWith("Actual:   ImportFailed: import failed");
        }

        @Test
        void ownExceptionWithTheSameNameInAnotherThreadIsShownWithItsPackage() {
            assertThatThrownBy(() -> pooled("get").invokeExpectingException(java.lang.IllegalArgumentException.class,
                    pool, new RobustnessFixtures.IllegalArgumentException("own")))
                    .hasMessageContaining("Expected: java.lang.IllegalArgumentException is thrown\n")
                    .hasMessageEndingWith("Actual:   java.util.concurrent.ExecutionException: "
                            + RobustnessFixtures.IllegalArgumentException.class.getName() + ": own");
        }

        @Test
        void exceptionOfAnotherThreadInAConstructor() {
            ConstructorWrapper<Object> ctor = new ConstructorWrapper<>(pooled, new Class<?>[]{Throwable.class}, "public");
            ConstructorWrapper<Object> ofAbstract = new ConstructorWrapper<>(
                    new W<>("AbstractPooled", "public static abstract"), new Class<?>[]{Throwable.class}, "protected");
            IllegalStateException boom = new IllegalStateException("boom");
            SecurityException security = new SecurityException("forbidden by the sandbox");
            for (ConstructorWrapper<Object> c : List.of(ctor, ofAbstract)) {
                assertThat(c.invokeExpectingException(IllegalStateException.class, boom)).isSameAs(boom);
                assertThatThrownBy(() -> c.invokeExpectingException(Exception.class, security)).isSameAs(security);
                assertThatThrownBy(() -> c.invoke(security)).isSameAs(security);
                assertThatThrownBy(() -> c.invoke(boom)).isExactlyInstanceOf(AssertionError.class).hasNoCause()
                        .hasMessageEndingWith("Actual:      ExecutionException: IllegalStateException: boom");
                assertThatThrownBy(() -> c.invoke(new AssertionError("checked by Ares")))
                        .isExactlyInstanceOf(AssertionError.class)
                        .hasMessageContaining("Input:       java.lang.AssertionError: checked by Ares")
                        .hasMessageEndingWith("Actual:      checked by Ares");
            }
        }

        @Test
        void exceptionOfAnotherThreadInACall() {
            MethodWrapper<Object, Integer> real = new MethodWrapper<>(pooled, "realPool", int.class, "public");
            assertThatThrownBy(() -> real.invokeOnSpecificObject(pool))
                    .isExactlyInstanceOf(AssertionError.class).hasNoCause()
                    .hasMessage("Method:   realPool()\nActual:   CompletionException: IllegalStateException: boom");
            SecurityException security = new SecurityException("forbidden by the sandbox");
            assertThatThrownBy(() -> pooled("get").invokeOnSpecificObject(pool, security)).isSameAs(security);
            // a failure gets the lines of the call, as in the same thread
            assertThatThrownBy(() -> pooled("get").invokeOnSpecificObjectWithContext(() -> "case 1", pool,
                    new AssertionError("checked by Ares")))
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessage("""
                            Method:   get(Throwable)
                            Scenario: case 1
                            Input:    java.lang.AssertionError: checked by Ares
                            Actual:   checked by Ares""");
        }

        @Test
        void theRuleItself() {
            assertThat(Invocations.isExpected(RuntimeException.class, new IllegalStateException())).isTrue();
            assertThat(Invocations.isExpected(IllegalArgumentException.class, new IllegalStateException())).isFalse();
            assertThat(Invocations.isExpected(RuntimeException.class, new SecurityException())).isFalse();
            assertThat(Invocations.isExpected(SecurityException.class, new SecurityException())).isTrue();
            assertThat(Invocations.isExpected(Error.class, new AssertionError())).isFalse();
            assertThat(Invocations.isExpected(AssertionError.class, new AssertionError())).isTrue();
            assertThat(Invocations.isExpected(Error.class, new OutOfMemoryError())).isFalse();
            assertThat(Invocations.isExpected(VirtualMachineError.class, new InternalError())).isTrue();
            assertThat(Invocations.isExpected(OutOfMemoryError.class, new OutOfMemoryError())).isTrue();
            assertThat(Invocations.isExpected(Error.class, new LinkageError())).isTrue();
        }
    }

    /** A lookup that fails must neither pass a structural test nor leave a wrapper half checked. */
    @Nested
    class FailedLookups {

        @Test
        void failedLookupIsRunAgainAndReportedEveryTime() {
            W<Object> counter = counter();
            AtomicReference<ClassWrapper<Object>> type = new AtomicReference<>();
            Supplier<ClassWrapper<Object>> notYet = type::get;
            MethodWrapper<Object, Object> self = new MethodWrapper<>(counter, "self", notYet, "public");

            assertThatThrownBy(self::getOverallExistence)
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("returned null");
            // a behaviour test reports the same cause, not a NullPointerException of a half checked wrapper
            assertThatThrownBy(() -> self.invoke())
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("returned null");
            for (int run = 1; run <= 2; run++) { // it never turns into a pass
                assertThatThrownBy(() -> StructuralLevenshtein.structuralTestTemplate(List.of(self)))
                        .as("run " + run)
                        .isInstanceOf(AssertionError.class)
                        .hasMessageContaining("could not be checked: IllegalStateException")
                        .hasMessageContaining("returned null");
            }

            type.set(counter); // the cause is gone: the next use runs the lookup again
            assertThat(self.getOverallExistence()).isEqualTo(EXACT);
            assertThat(self.invoke()).isInstanceOf(RobustnessFixtures.Counter.class);
            assertThatCode(() -> StructuralLevenshtein.structuralTestTemplate(List.of(self)))
                    .doesNotThrowAnyException();
        }

        @Test
        void wrapperThatStaysUncheckedFailsTheStructuralTest() {
            Wrapper<Object> unchecked = new Wrapper<>(counter(), "ghost") {
                @Override
                public void verifyExistence(boolean throwAssertion) {
                }

                @Override
                protected void findWithDeviation() {
                }

                @Override
                public String expectedToString() {
                    return "ghost";
                }

                @Override
                public String actualToString() {
                    return "ghost";
                }

                @Override
                protected void parseExistence() {
                }
            };
            assertThat(unchecked.getOverallExistence()).isEqualTo(UNCHECKED);
            assertThatThrownBy(() -> StructuralLevenshtein.structuralTestTemplate(List.of(unchecked)))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("UNCHECKED in RobustnessFixtures$Counter");
        }

        @Test
        void errorOfALookupIsReportedAndASecurityViolationIsPassedOn() {
            // fails on the first call only: the report asks the supplier again for the expected type name
            AtomicInteger calls = new AtomicInteger();
            W<Object> counter = counter();
            Supplier<ClassWrapper<Object>> overflowing = () -> {
                if (calls.getAndIncrement() == 0) {
                    throw new StackOverflowError();
                }
                return counter;
            };
            MethodWrapper<Object, Object> first = new MethodWrapper<>(counter, "self", overflowing, "public");
            assertThatThrownBy(() -> StructuralLevenshtein.structuralTestTemplate(List.of(first)))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("could not be checked: StackOverflowError");

            // again only on the first call, so the violation can only come from the lookup, not from the report
            AtomicInteger forbiddenCalls = new AtomicInteger();
            Supplier<ClassWrapper<Object>> forbidden = () -> {
                if (forbiddenCalls.getAndIncrement() == 0) {
                    throw new SecurityException("forbidden by the sandbox");
                }
                return counter;
            };
            MethodWrapper<Object, Object> second = new MethodWrapper<>(counter, "self", forbidden, "public");
            assertThatThrownBy(() -> StructuralLevenshtein.structuralTestTemplate(List.of(second)))
                    .isExactlyInstanceOf(SecurityException.class).hasMessage("forbidden by the sandbox");
        }

        @Test
        void staticInitializerThatOverflowsLeavesADeviationNotAPass() {
            AttributeWrapper<Object, Integer> attribute = new AttributeWrapper<>(
                    new W<>("OverflowingInit", "public static"), "counter", int.class, "private");
            assertThatCode(StaticStateReset::resetAll).doesNotThrowAnyException(); // as before any test
            assertThat(attribute.getOverallExistence()).isEqualTo(DEVIATES);
            assertThat(attribute.getUnexpectedModifiers()).containsExactly("static");
            assertThatThrownBy(() -> StructuralLevenshtein.structuralTestTemplate(List.of(attribute)))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("unexpected modifier: static");
        }

        @Test
        void resetBeforeATestSkipsAWrapperWhoseLookupFails() {
            Supplier<ClassWrapper<Object>> none = () -> null;
            AttributeWrapper<Object, Object> broken = new AttributeWrapper<>(counter(), "count", none, "private");
            assertThatCode(StaticStateReset::resetAll).doesNotThrowAnyException();
            // the test that uses the wrapper reports it
            assertThatThrownBy(broken::getOverallExistence).isInstanceOf(IllegalStateException.class);
        }

        @Test
        void resetBeforeATestPassesASecurityViolationOn() {
            // switched off again at the end: the wrapper stays registered until it is collected
            AtomicBoolean violating = new AtomicBoolean(true);
            W<Object> counter = counter();
            Supplier<ClassWrapper<Object>> forbidden = () -> {
                if (violating.get()) {
                    throw new SecurityException("forbidden by the sandbox");
                }
                return counter;
            };
            AttributeWrapper<Object, Object> attribute = new AttributeWrapper<>(counter, "count", forbidden, "private");
            try {
                assertThatThrownBy(StaticStateReset::resetAll).isExactlyInstanceOf(SecurityException.class);
            }
            finally {
                violating.set(false);
            }
            assertThatCode(StaticStateReset::resetAll).doesNotThrowAnyException();
            assertThat(attribute.getExpectedName()).isEqualTo("count");
        }
    }

    /** The default object of a class wrapper lasts for one test. */
    @Nested
    class DefaultObjects {

        private final W<Object> counter = counter();
        private final MethodWrapper<Object, Integer> increment =
                new MethodWrapper<>(counter, "increment", int.class, "public");

        @Test
        void defaultObjectIsNewAfterTheResetBeforeATest() {
            assertThat(increment.invoke()).isEqualTo(1);
            assertThat(increment.invoke()).isEqualTo(2); // one object within a test
            StaticStateReset.resetAll(); // as before the next test
            assertThat(increment.invoke()).isEqualTo(1);
        }

        @Test
        void everyCaseGroupStartsWithANewDefaultObject() {
            increment.invoke(); // e.g. in @BeforeEach, which JUnit runs once for all groups of a factory
            List<Integer> results = new ArrayList<>();
            for (DynamicTest test : Failure.caseGroupTestFactory("testIncrement", n -> results.add(increment.invoke()),
                    Failure.caseGroup("first", List.of(1, 2)), Failure.caseGroup("second", List.of(1)))) {
                assertThatCode(() -> test.getExecutable().execute()).doesNotThrowAnyException();
            }
            assertThat(results).containsExactly(1, 2, 1); // one object within a group
        }

        @Test
        void objectCreatedWithAConstructorWrapperIsForgottenToo() {
            ConstructorWrapper<Object> withStart =
                    new ConstructorWrapper<>(counter, new Class<?>[]{int.class}, "public");
            Object first = counter.getObj(false, withStart, 5);
            assertThat(counter.getObj(false, withStart, 5)).isSameAs(first);
            StaticStateReset.resetAll();
            assertThat(counter.getObj(false, withStart, 5)).isNotSameAs(first);
        }

        @Test
        void objectSetByTheTestIsKept() {
            Object own = counter.newObj();
            counter.setCachedObj(own);
            StaticStateReset.resetAll();
            assertThat(counter.getObj()).isSameAs(own);
        }

        @Test
        void defaultObjectCanBeKeptAcrossTests() {
            assertThat(LevenshteinSettings.isNewDefaultObjectPerTest()).isTrue();
            LevenshteinSettings.setNewDefaultObjectPerTest(false);
            assertThat(LevenshteinSettings.isNewDefaultObjectPerTest()).isFalse();
            Object first = counter.getObj();
            StaticStateReset.resetAll();
            assertThat(counter.getObj()).isSameAs(first);
            LevenshteinSettings.reset();
            assertThat(LevenshteinSettings.isNewDefaultObjectPerTest()).isTrue();
        }

        @Test
        void sharedOuterObjectOfAnInnerClassIsNewAfterTheReset() {
            W<Object> inner = new W<>("Outer$Inner", "public static");
            MethodWrapper<Object, Integer> use = new MethodWrapper<>(inner, "use", int.class, "public");
            assertThat(use.invoke()).isEqualTo(1);
            Object outer = inner.outerObj();
            assertThat(use.invokeOnSpecificObject(inner.newObj())).isEqualTo(2); // shared within a test
            StaticStateReset.resetAll();
            assertThat(inner.outerObj()).isNotSameAs(outer);
            assertThat(use.invoke()).isEqualTo(1);
        }
    }

    /** The extension as JUnit runs it: every test gets its own default object. */
    @Nested
    @ExtendWith(StaticStateReset.class)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class DefaultObjectPerTest {
        static final W<Object> COUNTER = counter();
        static final MethodWrapper<Object, Integer> INCREMENT =
                new MethodWrapper<>(COUNTER, "increment", int.class, "public");

        @BeforeEach
        void setUpUsesTheObjectOfTheTest() {
            assertThat(INCREMENT.invoke()).isEqualTo(1);
        }

        @Test
        @Order(1)
        void firstTestChangesTheDefaultObject() {
            assertThat(INCREMENT.invoke()).isEqualTo(2);
        }

        @Test
        @Order(2)
        void secondTestStartsWithANewDefaultObject() {
            assertThat(INCREMENT.invoke()).isEqualTo(2);
        }
    }

    /** Student code that runs while a failure is reported must not replace the report. */
    @Nested
    class StudentCodeInReports {

        private final W<Object> thrower = new W<>("Thrower", "public static");

        private MethodWrapper<Object, Void> method(String name) {
            return new MethodWrapper<>(thrower, name, void.class, "public");
        }

        @Test
        void exceptionWhoseMessageFailsIsStillReported() {
            assertThatThrownBy(() -> method("broken").invoke())
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessageContaining("Actual:   BrokenMessage: (getMessage() threw IllegalStateException)");
        }

        @Test
        void securityViolationInGetMessageIsPassedOn() {
            assertThatThrownBy(() -> method("forbiddenMessage").invoke())
                    .isExactlyInstanceOf(SecurityException.class).hasMessage("forbidden by the sandbox");
        }

        @Test
        void veryLongMessageIsCut() {
            assertThatThrownBy(() -> method("longMessage").invoke())
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessageContaining("IllegalStateException: " + "x".repeat(Invocations.MAX_MESSAGE_LENGTH) + "…")
                    .hasMessageNotContaining("x".repeat(Invocations.MAX_MESSAGE_LENGTH + 1));
            String atTheLimit = "y".repeat(Invocations.MAX_MESSAGE_LENGTH);
            assertThat(Invocations.describe(new IllegalStateException(atTheLimit)))
                    .isEqualTo("IllegalStateException: " + atTheLimit);
        }

        @Test
        void resultWhoseToStringFailsIsStillReported() {
            MethodWrapper<Object, String> weird = new MethodWrapper<>(thrower, "weird", String.class, "public");
            assertThatThrownBy(() -> weird.invoke())
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessage("The value BrokenToString (toString() threw IllegalStateException) of type "
                            + "BrokenToString cannot be converted to the expected type String.");
        }

        @Test
        void argumentWhoseEqualsFailsGetsANewObject() {
            W<Object> takes = new W<>("TakesObject", "public static");
            ConstructorWrapper<Object> ctor =
                    new ConstructorWrapper<>(takes, new Class<?>[]{Object.class}, "public");
            Object first = takes.getObj(false, ctor, new RobustnessFixtures.BrokenEquals());
            Object second = takes.getObj(false, ctor, new RobustnessFixtures.BrokenEquals());
            assertThat(second).isNotNull().isNotSameAs(first);
        }

        @Test
        void comparingArguments() {
            Object[] one = {1, "a", new int[]{2}};
            assertThat(Invocations.sameArguments(one, new Object[]{1, "a", new int[]{2}})).isTrue();
            assertThat(Invocations.sameArguments(one, new Object[]{1, "b", new int[]{2}})).isFalse();
            assertThat(Invocations.sameArguments(null, one)).isFalse();
            // another StringBuilder may be changed later: it is another argument, also with the same text
            assertThat(Invocations.sameArguments(new Object[]{new StringBuilder("a")},
                    new Object[]{new StringBuilder("a")})).isFalse();
            assertThat(Invocations.sameArguments(new Object[]{new RobustnessFixtures.BrokenEquals()},
                    new Object[]{new RobustnessFixtures.BrokenEquals()})).isFalse();
            assertThatThrownBy(() -> Invocations.sameArguments(new Object[]{new RobustnessFixtures.ForbiddenEquals()},
                    new Object[]{new RobustnessFixtures.ForbiddenEquals()}))
                    .isExactlyInstanceOf(SecurityException.class);
        }

        @Test
        void staticAttributeOfAClassThatCannotBeInitialisedFailsReadably() {
            AttributeWrapper<Object, Integer> read = new AttributeWrapper<>(
                    new W<>("BrokenRead", "public static"), "value", int.class, "public", "static");
            assertThatThrownBy(() -> read.getValue())
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessage("Could not access value of attribute 'value' in RobustnessFixtures$BrokenRead. "
                            + "Cause: ExceptionInInitializerError: IllegalStateException: broken static");
            AttributeWrapper<Object, Integer> write = new AttributeWrapper<>(
                    new W<>("BrokenWrite", "public static"), "value", int.class, "public", "static");
            assertThatThrownBy(() -> write.setValue(5))
                    .isExactlyInstanceOf(AssertionError.class)
                    .hasMessage("Could not set value of attribute 'value' in RobustnessFixtures$BrokenWrite.\n"
                            + "ExceptionInInitializerError: IllegalStateException: broken static");
        }

        private void assertBlocked(ThrowableAssert.ThrowingCallable use) {
            for (int i = 1; i <= 2; i++) { // the JVM reports the exception only for the first use of the class
                assertThatThrownBy(use).as("use " + i).isExactlyInstanceOf(SecurityException.class)
                        .hasMessage("blocked by Ares\n(second line)");
            }
        }

        @Test
        void blockedOperationInAStaticInitializerIsShownForEveryUseOfTheClass() {
            W<Object> init = new W<>("BlockedInit", "public static");
            assertBlocked(() -> new ConstructorWrapper<>(init, new Class<?>[0], "public").invoke());
            assertBlocked(() -> init.getObj(true));
            assertBlocked(() -> new AttributeWrapper<>(init, "value", int.class, "public", "static").getValue());
            assertBlocked(() -> new ConstructorWrapper<>(init, new Class<?>[0], "public")
                    .invokeExpectingException(Throwable.class));

            MethodWrapper<Object, Integer> twice = new MethodWrapper<>(new W<>("BlockedInitOfAMethod", "public static"),
                    "twice", int.class, new Class<?>[]{int.class}, "public", "static");
            assertBlocked(() -> twice.invokeOnSpecificObject(null, 1));
            assertBlocked(() -> twice.invokeExpectingException(Throwable.class, null, 1));

            W<Object> sub = new W<>("ExtendsBlockedInit", "public static");
            assertBlocked(() -> sub.getObj(true));
            assertBlocked(() -> new MethodWrapper<>(sub, "twice", int.class, new Class<?>[]{int.class}, "public", "static")
                    .invokeExpectingException(Throwable.class, null, 1));

            W<Object> wrapped = new W<>("BlockedInitWrapped", "public static");
            assertBlocked(() -> new MethodWrapper<>(wrapped, "twice", int.class, new Class<?>[]{int.class}, "public", "static")
                    .invokeOnSpecificObject(null, 1));
            assertBlocked(() -> wrapped.getObj(true));
            assertBlocked(() -> new MethodWrapper<>(new W<>("UsesBlockedInitWrapped", "public static"), "use", int.class,
                    "public").invokeExpectingException(Throwable.class, null));

            W<Object> written = new W<>("BlockedInitWritten", "public static");
            assertBlocked(() -> new AttributeWrapper<>(written, "value", int.class, "public", "static").setValue(1));

            W<Object> noDefault = new W<>("BlockedInitWithoutConstructor", "public static");
            assertBlocked(noDefault::newObjWithoutConstructor);
            assertBlocked(() -> ClassWrapper.outerInstance(RobustnessFixtures.BlockedInitWithoutConstructor.class));

            W<Object> mocked = new W<>("BlockedInitAbstract", "public static abstract");
            assertBlocked(() -> mocked.mock().obj());

            MethodWrapper<Object, Integer> use =
                    new MethodWrapper<>(new W<>("UsesBlockedInit", "public static"), "use", int.class, "public");
            assertBlocked(() -> use.invoke());
            assertBlocked(() -> use.invokeExpectingException(Throwable.class, null));
        }

        @Test
        void wrappedBlockedOperationIsShownForLaterUsesIfAnAttributeIsUsedFirst() {
            W<Object> read = new W<>("BlockedInitWrappedRead", "public static");
            AttributeWrapper<Object, Integer> value = new AttributeWrapper<>(read, "value", int.class, "public", "static");
            assertBlocked(value::getValue);
            assertBlocked(() -> read.getObj(true));
            W<Object> written = new W<>("BlockedInitWrappedWritten", "public static");
            assertBlocked(() -> new AttributeWrapper<>(written, "value", int.class, "public", "static").setValue(1));
            // recording the initial value of an unexpectedly static attribute is the first use of the class
            W<Object> reset = new W<>("BlockedInitWrappedReset", "public static");
            StaticStateReset.snapshot(reset.getClazz().getFields()[0]);
            assertBlocked(() -> reset.getObj(true));
        }

        @Test
        void staticInitializerWithAnOwnSecurityExceptionIsReportedAsBefore() {
            W<Object> own = new W<>("OwnSecurityExceptionInInit", "public static");
            AttributeWrapper<Object, Integer> value = new AttributeWrapper<>(own, "value", int.class, "public", "static");
            for (int i = 1; i <= 2; i++) {
                assertThatThrownBy(value::getValue).as("use " + i).isExactlyInstanceOf(AssertionError.class)
                        .hasMessageEndingWith("Cause: ExceptionInInitializerError: SecurityException: own");
            }
        }

        @Test
        void failedInitialisationOfTheClassOfAConstructorNamesTheReason() {
            ConstructorWrapper<Object> ctor = new ConstructorWrapper<>(
                    new W<>("OwnSecurityExceptionInInitCreated", "public static"), new Class<?>[0], "public");
            for (int i = 1; i <= 2; i++) {
                for (ThrowableAssert.ThrowingCallable call : List.<ThrowableAssert.ThrowingCallable>of(ctor::invoke,
                        () -> ctor.invokeExpectingException(Throwable.class))) { // no expected exception
                    assertThatThrownBy(call).as("use " + i).isExactlyInstanceOf(AssertionError.class)
                            .hasMessage("Class OwnSecurityExceptionInInitCreated cannot be used because the initialisation"
                                    + " of its static attributes fails. Error: ExceptionInInitializerError:"
                                    + " SecurityException: own");
                }
            }
        }

        @Test
        void errorOfAStaticInitializerIsReportedForEveryUseOfTheConstructor() {
            ConstructorWrapper<Object> ctor = new ConstructorWrapper<>(
                    new W<>("OverflowingInitCreated", "public static"), new Class<?>[0], "public");
            for (int i = 1; i <= 2; i++) {
                assertThatThrownBy(ctor::invoke).as("use " + i).isExactlyInstanceOf(AssertionError.class)
                        .hasMessageContaining("Actual:      StackOverflowError\nHint: ");
                assertThat(ctor.invokeExpectingException(StackOverflowError.class)).isNotNull();
            }
        }
    }
}
