package io.github.valentinherrmann.levenshtein;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.valentinherrmann.levenshtein.ClassWrapperTest.W;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link Failure}, the one block of every behaviour failure, and of its use by the framework.
 */
class FailureTest {

    @BeforeEach
    void english() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
    }

    @AfterEach
    void resetSettings() {
        LevenshteinSettings.reset();
    }

    @Test
    void allLinesInOrderAndAligned() {
        String message = Failure.of("calculateLoudness(double, double)")
                .scenario("generated case 3, seed 2040003")
                .input("volume = 12.50, crowdNoise = 3.00")
                .expected(31.25).actual(27.0)
                .cases(2, 10)
                .message();
        assertThat(message).isEqualTo("""
                Method:   calculateLoudness(double, double)
                Scenario: generated case 3, seed 2040003
                Input:    volume = 12.50, crowdNoise = 3.00
                Expected: 31.25
                Actual:   27.00
                (2 of 10 cases failed)""");
    }

    @Test
    void germanLabelsAreAlignedToTheLongestLabel() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.DEUTSCH);
        String message = Failure.of("f(int)").scenario("Fall 1").arguments(3).expected(1).actual(2).cases(1, 4).message();
        assertThat(message).isEqualTo("""
                Methode:     f(int)
                Szenario:    Fall 1
                Eingabe:     3
                Erwartet:    1
                Tatsächlich: 2
                (1 von 4 Fällen fehlgeschlagen)""");
    }

    @Test
    void linesThatAreNotSetAreLeftOut() {
        assertThat(Failure.of((String) null).actual("x").message()).isEqualTo("Actual:   \"x\"");
        assertThat(Failure.of("f()").scenario("  ").input(null).arguments().expectedText("ok").message())
                .isEqualTo("Method:   f()\nExpected: ok");
    }

    @Test
    void casesLineOnlyForMoreThanOneCase() {
        assertThat(Failure.of("f()").actual(1).cases(1, 1).message()).doesNotContain("cases");
        assertThat(Failure.of("f()").actual(1).cases(3, 7).message()).endsWith("\n(3 of 7 cases failed)");
    }

    @Test
    void multiLineValuesAreIndented() {
        assertThat(Failure.of("f()").actualText("line 1\nline 2").message())
                .isEqualTo("Method:   f()\nActual:   line 1\n          line 2");
    }

    @Test
    void valuesAreFormattedTheSameWayEverywhere() {
        assertThat(Failure.format(31.25)).isEqualTo("31.25");
        assertThat(Failure.format(2.0)).isEqualTo("2.00");
        assertThat(Failure.format(1.005f)).isEqualTo("1.00");
        assertThat(Failure.format(-0.125)).isEqualTo("-0.13");
        assertThat(Failure.format(Double.NaN)).isEqualTo("NaN");
        assertThat(Failure.format(Double.POSITIVE_INFINITY)).isEqualTo("Infinity");
        assertThat(Failure.format(1e300)).isEqualTo("1.0E300");
        assertThat(Failure.format(1e-5)).isEqualTo("1.0E-5"); // not shown as 0.00
        assertThat(Failure.format(0.0)).isEqualTo("0.00");
        assertThat(Failure.format(42)).isEqualTo("42");
        assertThat(Failure.format("text")).isEqualTo("\"text\"");
        assertThat(Failure.format('c')).isEqualTo("'c'");
        assertThat(Failure.format(null)).isEqualTo("null");
        assertThat(Failure.format(true)).isEqualTo("true");
        assertThat(Failure.format(new int[]{1, 2})).isEqualTo("[1, 2]");
        assertThat(Failure.format(new double[]{1.5})).isEqualTo("[1.50]");
        assertThat(Failure.format(List.of("a", 2.5))).isEqualTo("[\"a\", 2.50]");
        assertThat(Failure.format(new Object[]{new int[]{1}, Arrays.asList(null, 'x')})).isEqualTo("[[1], [null, 'x']]");
    }

    @Test
    void valuesThatOnlyLookEqualAfterRoundingAreShownExactly() {
        assertThat(Failure.of("f()").expected(2.5).actual(2.4999).message())
                .isEqualTo("Method:   f()\nExpected: 2.5\nActual:   2.4999");
        assertThat(Failure.of("f()").expected(new double[]{0.1}).actual(new double[]{0.1000001}).message())
                .endsWith("Expected: [0.1]\nActual:   [0.1000001]");
        // equal values or different texts keep the rounded form
        assertThat(Failure.of("f()").expected(2.5).actual(2.6).message()).endsWith("Expected: 2.50\nActual:   2.60");
        assertThat(Failure.of("f()").expected(2.5).actualText("2.50").message()).endsWith("Actual:   2.50");
    }

    @Test
    void decimalsCanBeConfigured() {
        LevenshteinSettings.setDecimals(4);
        assertThat(Failure.format(31.25)).isEqualTo("31.2500");
        LevenshteinSettings.setDecimals(0);
        assertThat(Failure.format(31.25)).isEqualTo("31");
        assertThatThrownBy(() -> LevenshteinSettings.setDecimals(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LevenshteinSettings.setDecimals(16)).isInstanceOf(IllegalArgumentException.class);
        LevenshteinSettings.reset();
        assertThat(LevenshteinSettings.getDecimals()).isEqualTo(LevenshteinSettings.DEFAULT_DECIMALS);
    }

    @Test
    void textsAreComparedByContent() {
        // equal texts are no difference that rounding hides, so the rounded form is kept
        Object[] expected = {2.5, new StringBuilder("a")};
        assertThat(Failure.of("f()").expected(expected).actual(new Object[]{2.5, new StringBuilder("a")}).message())
                .endsWith("Expected: [2.50, \"a\"]\nActual:   [2.50, \"a\"]");
        assertThat(Failure.of("f()").expected(expected).actual(new Object[]{2.4999, new StringBuilder("a")}).message())
                .endsWith("Expected: [2.5, \"a\"]\nActual:   [2.4999, \"a\"]");
        assertThat(Failure.of("f()").expected("a").actual(new StringBuilder()).message())
                .endsWith("Expected: \"a\"\nActual:   \"\"");
    }

    @Test
    void exceptionOfAnotherThreadIsShownWithItsHint() {
        Failure overflow = Failure.of("f()").thrown(new java.util.concurrent.ExecutionException(new StackOverflowError()));
        assertThat(overflow.message()).isEqualTo("""
                Method:   f()
                Actual:   ExecutionException: StackOverflowError
                Hint: a StackOverflowError usually means endless recursion (a method keeps calling itself).""");
        assertThat(Failure.isResourceError(overflow.error())).isTrue();
        SecurityException security = new SecurityException("blocked");
        assertThat(catchThrowable(() -> Failure.call(() -> {
            throw new java.util.concurrent.ExecutionException(security);
        }))).isSameAs(security);
    }

    @Test
    void errorHasNoCause() {
        AssertionError error = Failure.of("f()").thrown(new IllegalStateException("broken", new RuntimeException("inner")))
                .error();
        assertThat(error).hasNoCause().hasMessage("Method:   f()\nActual:   IllegalStateException: broken");
    }

    @Test
    void stackOverflowAddsAHint() {
        assertThat(Failure.of("f()").thrown(new StackOverflowError()).message()).isEqualTo("""
                Method:   f()
                Actual:   StackOverflowError
                Hint: a StackOverflowError usually means endless recursion (a method keeps calling itself).""");
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.DEUTSCH);
        assertThat(Failure.of("f()").thrown(new StackOverflowError()).message()).contains("endlose Rekursion");
    }

    @Test
    void outOfMemoryAddsAHint() {
        assertThat(Failure.of("f()").thrown(new OutOfMemoryError("Java heap space")).message()).isEqualTo("""
                Method:   f()
                Actual:   OutOfMemoryError: Java heap space
                Hint: an OutOfMemoryError usually means that a loop keeps making a String or a list bigger and never ends.""");
        // also as the cause of another exception
        assertThat(Failure.of("f()").thrown(new IllegalStateException("wrapped", new OutOfMemoryError())).message())
                .endsWith("a loop keeps making a String or a list bigger and never ends.");
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.DEUTSCH);
        assertThat(Failure.of("f()").thrown(new OutOfMemoryError()).message())
                .contains("Schleife hin, die einen String oder eine Liste immer weiter vergrößert");
    }

    @Test
    void hintIsFoundInTheFirstFiveExceptionsOfTheCauseChain() {
        assertThat(Failure.of("f()").thrown(wrapped(new OutOfMemoryError(), 4)).message()).contains("Hint:");
        assertThat(Failure.of("f()").thrown(wrapped(new OutOfMemoryError(), 5)).message()).doesNotContain("Hint:");
    }

    private static Throwable wrapped(Throwable t, int times) {
        for (int i = 0; i < times; i++) {
            t = new IllegalStateException("wrapper " + i, t);
        }
        return t;
    }

    @Test
    void otherErrorsOfTheVirtualMachineHaveNoHint() {
        assertThat(Failure.of("f()").thrown(new InternalError("broken")).message()).isEqualTo("""
                Method:   f()
                Actual:   InternalError: broken""");
    }

    @Test
    void callReturnsTheResultOrReportsTheException() {
        assertThat(Failure.call(() -> 42)).isEqualTo(42);
        Failure.call(() -> { });
        Throwable thrown = catchThrowable(() -> Failure.call(() -> { throw new IllegalArgumentException("bad"); }));
        assertThat(thrown).isInstanceOf(AssertionError.class).hasNoCause()
                .hasMessage("Actual:   IllegalArgumentException: bad");
        Throwable checked = catchThrowable(() -> Failure.call(() -> { throw new java.io.IOException("io"); }));
        assertThat(checked).isInstanceOf(AssertionError.class).hasMessage("Actual:   IOException: io");
        Throwable overflow = catchThrowable(() -> Failure.call(FailureTest::recurse));
        assertThat(overflow).isInstanceOf(AssertionError.class).hasNoCause()
                .hasMessageStartingWith("Actual:   StackOverflowError")
                .hasMessageContaining("Hint:");
    }

    @Test
    void callPassesFailuresAndSecurityViolationsOn() {
        AssertionError assertion = new AssertionError("from Ares");
        assertThat(catchThrowable(() -> Failure.call(() -> { throw assertion; }))).isSameAs(assertion);
        SecurityException security = new SecurityException("blocked");
        assertThat(catchThrowable(() -> Failure.call(() -> { throw security; }))).isSameAs(security);
    }

    @Test
    void callReportsAnOutOfMemoryErrorWithAHint() {
        Throwable memory = catchThrowable(() -> Failure.call(() -> { throw new OutOfMemoryError("full"); }));
        assertThat(memory).isInstanceOf(AssertionError.class).hasNoCause().hasMessage("""
                Actual:   OutOfMemoryError: full
                Hint: an OutOfMemoryError usually means that a loop keeps making a String or a list bigger and never ends.""");
    }

    @Test
    void ofWrapperShowsNameAndParameterTypes() {
        W<Object> calls = ClassWrapperTest.fixture("Calls", "public static");
        MethodWrapper<Object, Double> divide =
                new MethodWrapper<>(calls, "divide", double.class, new Class<?>[]{double.class, double.class}, "public");
        ConstructorWrapper<Object> ctor = new ConstructorWrapper<>(calls, new Class<?>[]{String[].class}, "public");
        assertThat(Failure.of(divide).message()).isEqualTo("Method:   divide(double, double)");
        assertThat(Failure.of(ctor).message()).isEqualTo("Constructor: Fixtures$Calls(String[])");
        // the student's actual name and types, not the expected ones
        W<Object> typos = ClassWrapperTest.fixture("Typos", "public static");
        MethodWrapper<Object, Integer> deviating =
                new MethodWrapper<>(typos, "devide", int.class, new Class<?>[]{int.class, int.class}, "public");
        assertThat(Failure.of(deviating).message()).isEqualTo("Method:   divide(int, int)");
        MethodWrapper<Object, Integer> missing =
                new MethodWrapper<>(typos, "somethingElseEntirely", int.class, new Class<?>[]{int.class}, "public");
        assertThat(Failure.of(missing).message()).isEqualTo("Method:   somethingElseEntirely(int)");
        assertThat(Failure.of((MethodWrapper<?, ?>) null).actual(1).message()).isEqualTo("Actual:   1");
    }

    /** No framework failure of a student exception contains a stack trace or a cause, in both languages. */
    @Test
    void resourceErrorsAreDetectedWithoutReadingTheMessage() {
        AssertionError outOfMemory = Failure.of("f()").thrown(new OutOfMemoryError("Java heap space")).error();
        AssertionError stackOverflow = Failure.of("f()").thrown(new StackOverflowError()).error();
        AssertionError asCause = Failure.of("f()").thrown(new RuntimeException(new OutOfMemoryError())).error();
        assertThat(List.of(outOfMemory, stackOverflow, asCause)).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(AssertionError.class).hasNoCause();
            assertThat(Failure.isResourceError(e)).isTrue();
        });
        // a block from Failure.call, too
        assertThat(Failure.isResourceError(catchThrowable(() -> Failure.call(FailureTest::recurse)))).isTrue();

        assertThat(Failure.isResourceError(Failure.of("f()").thrown(new IllegalStateException("x")).error())).isFalse();
        assertThat(Failure.isResourceError(Failure.of("f()").expected(1).actual(2).error())).isFalse();
        assertThat(Failure.isResourceError(Failure.of("f()").thrown(new InternalError("vm")).error())).isFalse();
        // the hint on a different object (#49) is no resource error
        Failure otherObject = Failure.of("f()").expected(1).actual(2).hint(Messages.GETTERS_SETTERS_OTHER_OBJECT_HINT);
        assertThat(otherObject.isResourceError()).isFalse();
        assertThat(Failure.isResourceError(otherObject.error())).isFalse();
        assertThat(otherObject.hint()).isEqualTo(Messages.GETTERS_SETTERS_OTHER_OBJECT_HINT);
        assertThat(Failure.of("f()").thrown(new StackOverflowError()).isResourceError()).isTrue();
        assertThat(Failure.of("f()").thrown(new OutOfMemoryError()).isResourceError()).isTrue();
        // the same text is not enough
        assertThat(Failure.isResourceError(new AssertionError(outOfMemory.getMessage()))).isFalse();
        assertThat(Failure.isResourceError(new AssertionError("x", new OutOfMemoryError()))).isTrue();
        assertThat(Failure.isResourceError(null)).isFalse();
        // the errors of the virtual machine themselves
        assertThat(Failure.isResourceError(new OutOfMemoryError())).isTrue();
        assertThat(Failure.isResourceError(new StackOverflowError())).isTrue();
        assertThat(Failure.isResourceError(new IllegalStateException())).isFalse();
    }

    @Test
    void inCallPassesAFailureOnIfTheCallHasNeitherScenarioNorInput() {
        AssertionError plain = new AssertionError("checked by Ares");
        assertThat(Failure.inCall(plain, Failure.of("f()"))).isSameAs(plain);
    }

    @Test
    void inCallShowsAnotherFailureInTheActualLine() {
        assertThat(Failure.inCall(new AssertionError("no such method"), Failure.of("f()").scenario("case 2")))
                .hasMessage("""
                        Method:   f()
                        Scenario: case 2
                        Actual:   no such method""");
        assertThat(Failure.inCall(new AssertionError(), Failure.of("g(int)").arguments(new Object[] {3})))
                .hasMessage("""
                        Method:   g(int)
                        Input:    3
                        Actual:   AssertionError""");
    }

    @Test
    void inCallGivesABlockWithoutScenarioTheScenarioOfTheCall() {
        AssertionError inner = Failure.of("h()").expected(1).actual(2).error();
        assertThat(Failure.inCall(inner, Failure.of("f()").scenario("case 2").input("x")))
                .hasMessage("""
                        Method:   h()
                        Scenario: case 2
                        Expected: 1
                        Actual:   2""");
        // a block keeps its own scenario, and a call without one changes nothing
        AssertionError withScenario = Failure.of("h()").scenario("case 1").actual(2).error();
        assertThat(Failure.inCall(withScenario, Failure.of("f()").scenario("case 2"))).isSameAs(withScenario);
        assertThat(Failure.inCall(inner, Failure.of("f()").input("x"))).isSameAs(inner);
    }

    @Test
    void laterChangesOfTheBuilderDoNotChangeAnError() {
        Failure failure = Failure.of("f()").thrown(new OutOfMemoryError());
        AssertionError first = failure.error();
        failure.thrown(new IllegalStateException());
        AssertionError second = failure.error();
        assertThat(Failure.isResourceError(first)).isTrue();
        assertThat(Failure.isResourceError(second)).isFalse();
    }

    @Test
    void forEachCasePassesIfAllCasesPass() {
        List<Integer> seen = new java.util.ArrayList<>();
        Failure.forEachCase(List.of(1, 2, 3), seen::add);
        assertThat(seen).containsExactly(1, 2, 3);
        Failure.forEachCase(List.of(), n -> {
            throw new AssertionError("never");
        });
    }

    @Test
    void forEachCaseReportsTheFirstFailureWithTheNumberOfFailedCases() {
        List<Integer> seen = new java.util.ArrayList<>();
        Throwable thrown = catchThrowable(() -> Failure.forEachCase(List.of(1, 2, 3, 4, 5), n -> {
            seen.add(n);
            if (n % 2 == 0) {
                throw Failure.of("square(int)").arguments(n).expected(n * n).actual(n).error();
            }
        }));
        assertThat(seen).containsExactly(1, 2, 3, 4, 5);
        assertThat(thrown).isExactlyInstanceOf(AssertionError.class).hasNoCause().hasMessage("""
                Method:   square(int)
                Input:    2
                Expected: 4
                Actual:   2
                (2 of 5 cases failed)""");
        assertThat(Failure.isResourceError(thrown)).isFalse();
    }

    @Test
    void forEachCasePrefersTheFirstResourceError() {
        Throwable thrown = catchThrowable(() -> Failure.forEachCase(List.of(1, 2, 3, 4), n -> {
            if (n == 1) {
                throw Failure.of("grow(int)").arguments(n).expected(1).actual(2).error();
            }
            if (n == 3) {
                throw Failure.of("grow(int)").arguments(n).thrown(new OutOfMemoryError("Java heap space")).error();
            }
            if (n == 4) {
                throw Failure.of("grow(int)").arguments(n).thrown(new StackOverflowError()).error();
            }
        }));
        assertThat(thrown).isExactlyInstanceOf(AssertionError.class).hasNoCause().hasMessage("""
                Method:   grow(int)
                Input:    3
                Actual:   OutOfMemoryError: Java heap space
                (3 of 4 cases failed)
                Hint: an OutOfMemoryError usually means that a loop keeps making a String or a list bigger and never ends.""");
        assertThat(Failure.isResourceError(thrown)).isTrue();
    }

    @Test
    void forEachCaseAddsTheNumberOfFailedCasesToOtherFailures() {
        List<org.opentest4j.AssertionFailedError> originals = new java.util.ArrayList<>();
        Throwable thrown = catchThrowable(() -> Failure.forEachCase(List.of("a", "b", "c"), s -> {
            if (!s.equals("b")) {
                try {
                    assertThat(s).isEqualTo("b");
                } catch (org.opentest4j.AssertionFailedError e) {
                    originals.add(e);
                    throw e;
                }
            }
        }));
        // AssertJ's AssertionFailedError keeps its type and values, e.g. for the diff view of an IDE
        assertThat(thrown).isExactlyInstanceOf(org.opentest4j.AssertionFailedError.class).hasNoCause();
        assertThat(thrown.getMessage()).contains("\"a\"").endsWith("\n(2 of 3 cases failed)");
        org.opentest4j.AssertionFailedError withValues = (org.opentest4j.AssertionFailedError) thrown;
        assertThat(withValues.getExpected().getValue()).isEqualTo(originals.get(0).getExpected().getValue());
        assertThat(withValues.getActual().getValue()).isEqualTo(originals.get(0).getActual().getValue());
        assertThat(withValues.isActualDefined()).isTrue();

        Throwable withoutValues = catchThrowable(() -> Failure.forEachCase(List.of(1, 2), n -> {
            throw new org.opentest4j.AssertionFailedError("plain " + n);
        }));
        assertThat(withoutValues).isExactlyInstanceOf(org.opentest4j.AssertionFailedError.class)
                .hasMessage("plain 1\n(2 of 2 cases failed)");
        assertThat(((org.opentest4j.AssertionFailedError) withoutValues).isExpectedDefined()).isFalse();

        // only one of the values defined: none is kept
        Throwable expectedOnly = catchThrowable(() -> Failure.forEachCase(List.of(1, 2), n -> {
            throw new org.opentest4j.AssertionFailedError("half", 1, 2) {
                @Override
                public boolean isActualDefined() {
                    return false;
                }
            };
        }));
        assertThat(((org.opentest4j.AssertionFailedError) expectedOnly).isExpectedDefined()).isFalse();
        Throwable actualOnly = catchThrowable(() -> Failure.forEachCase(List.of(1, 2), n -> {
            throw new org.opentest4j.AssertionFailedError("half", 1, 2) {
                @Override
                public boolean isExpectedDefined() {
                    return false;
                }
            };
        }));
        assertThat(((org.opentest4j.AssertionFailedError) actualOnly).isActualDefined()).isFalse();

        // a plain AssertionError stays one; without a message its class name is shown, not "null"
        Throwable noMessage = catchThrowable(() -> Failure.forEachCase(List.of(1, 2, 3), n -> {
            if (n != 2) {
                throw new AssertionError();
            }
        }));
        assertThat(noMessage).isExactlyInstanceOf(AssertionError.class).hasNoCause()
                .hasMessage("AssertionError\n(2 of 3 cases failed)");

        // a single case is passed on unchanged
        AssertionError only = new AssertionError("only");
        assertThat(catchThrowable(() -> Failure.forEachCase(List.of(1), n -> {
            throw only;
        }))).isSameAs(only);
    }

    @Test
    void forEachCaseKeepsTheCountOfABlockThatCountsItsOwnCases() {
        AssertionError inner = Failure.of("getPrice()").expected(1).actual(2).cases(10, 15).error();
        Throwable thrown = catchThrowable(() -> Failure.forEachCase(List.of(1, 2, 3), n -> {
            if (n == 2) {
                throw inner;
            }
        }));
        assertThat(thrown).isSameAs(inner);
        assertThat(thrown.getMessage()).endsWith("\n(10 of 15 cases failed)");

        // a block that checked a single case gets the count of forEachCase
        Throwable single = catchThrowable(() -> Failure.forEachCase(List.of(1, 2, 3), n -> {
            if (n != 2) {
                throw Failure.of("f()").actual(n).cases(1, 1).error();
            }
        }));
        assertThat(single).hasMessage("Method:   f()\nActual:   1\n(2 of 3 cases failed)");
    }

    @Test
    void forEachCaseShowsValuesThatOnlyLookEqualAfterRoundingExactly() {
        Throwable thrown = catchThrowable(() -> Failure.forEachCase(List.of(1, 2), n -> {
            throw Failure.of("f()").expected(2.5).actual(2.4999).error();
        }));
        assertThat(thrown).hasMessage("Method:   f()\nExpected: 2.5\nActual:   2.4999\n(2 of 2 cases failed)");
    }

    @Test
    void forEachCasePassesOnOtherExceptionsAtOnce() {
        List<Integer> seen = new java.util.ArrayList<>();
        IllegalStateException bug = new IllegalStateException("bug in the test");
        assertThat(catchThrowable(() -> Failure.forEachCase(List.of(1, 2, 3), n -> {
            seen.add(n);
            if (n == 2) {
                throw bug;
            }
        }))).isSameAs(bug);
        assertThat(seen).containsExactly(1, 2);
        assertThatThrownBy(() -> Failure.forEachCase(null, n -> { })).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Failure.forEachCase(List.of(1), null)).isInstanceOf(NullPointerException.class);
    }

    private static List<String> names(List<DynamicTest> tests) {
        return tests.stream().map(DynamicTest::getDisplayName).toList();
    }

    private static Throwable run(DynamicTest test) {
        return catchThrowable(() -> test.getExecutable().execute());
    }

    @Test
    void caseGroupTestFactoryCreatesOneTestPerGroupInOrder() {
        List<Object> checked = new ArrayList<>();
        List<DynamicTest> tests = Failure.caseGroupTestFactory("testSquare", n -> {
                    checked.add(n);
                    if (n.doubleValue() < 0) {
                        throw Failure.of("square(double)").arguments(n).expected(1).actual(2).error();
                    }
                },
                Failure.caseGroup("positive", List.of(1, 2)),
                Failure.caseGroup("negative", List.of(-1.5, 3.0, -2.0)),
                Failure.caseGroup("big", List.of(10L)));
        assertThat(names(tests)).containsExactly("testSquare[positive]", "testSquare[negative]", "testSquare[big]");
        assertThat(checked).as("no case runs while the tests are created").isEmpty();

        assertThat(run(tests.get(0))).isNull();
        assertThat(run(tests.get(1))).isExactlyInstanceOf(AssertionError.class).hasMessage("""
                Method:   square(double)
                Input:    -1.50
                Expected: 1
                Actual:   2
                (2 of 3 cases failed)""");
        assertThat(run(tests.get(2))).as("not affected by the failed group").isNull();
        assertThat(checked).containsExactly(1, 2, -1.5, 3.0, -2.0, 10L);
    }

    @Test
    void caseGroupTestsAreReportedByNameNotByPosition() {
        DynamicTest test = Failure.caseGroupTestFactory("testF", s -> { }, Failure.caseGroup("a", List.of("x"))).get(0);
        // without an own source Surefire reports "chooseProp()[1]"
        assertThat(test.getTestSourceUri()).contains(URI.create("levenshtein:case-group"));
    }

    @Test
    void casesOfAGroupAreReadOnceInsideItsTest() {
        AtomicInteger reads = new AtomicInteger();
        Iterable<String> cases = () -> {
            reads.incrementAndGet();
            return List.of("a", "b").iterator();
        };
        Iterable<String> broken = () -> {
            throw new IllegalStateException("student code");
        };
        List<DynamicTest> tests = Failure.caseGroupTestFactory("testF", s -> { },
                Failure.caseGroup("broken", broken), Failure.caseGroup("ok", cases));
        assertThat(reads).hasValue(0);
        assertThat(run(tests.get(0))).isInstanceOf(IllegalStateException.class);
        assertThat(run(tests.get(1))).isNull();
        assertThat(reads).hasValue(1);
    }

    @Test
    void caseGroupWithoutCasesFailsInsteadOfPassing() {
        List<DynamicTest> tests = Failure.caseGroupTestFactory("testF", s -> { },
                Failure.caseGroup("empty", List.of()), Failure.caseGroup("ok", List.of("a")));
        assertThat(run(tests.get(0))).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Case group testF[empty] has no cases, so it would always pass");
        assertThat(run(tests.get(1))).isNull();
    }

    @Test
    void caseGroupTestFactoryRejectsWrongUse() {
        Failure.CaseGroup<String> group = Failure.caseGroup("a", List.of("x"));
        for (String blank : new String[] {null, "", " "}) {
            assertThatThrownBy(() -> Failure.caseGroupTestFactory(blank, s -> { }, group))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("The name of the test factory must not be blank");
            assertThatThrownBy(() -> Failure.caseGroup(blank, List.of("x")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("The name of a case group must not be blank");
        }
        assertThatThrownBy(() -> Failure.caseGroupTestFactory("testF", s -> { }))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Test factory testF has no case groups");
        assertThatThrownBy(() -> Failure.caseGroupTestFactory("testF", s -> { }, group, Failure.caseGroup("a", List.of("y"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Duplicate case group: testF[a]");
        assertThatThrownBy(() -> Failure.caseGroupTestFactory("testF", s -> { }, group, Failure.caseGroup("A", List.of("y"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Duplicate case group: testF[A]");
        assertThatThrownBy(() -> Failure.caseGroupTestFactory("testF", null, group))
                .isInstanceOf(NullPointerException.class).hasMessage("body");
        assertThatThrownBy(() -> Failure.caseGroup("a", null))
                .isInstanceOf(NullPointerException.class).hasMessage("cases");
    }

    @Test
    void frameworkFailuresHaveNoStackTraceInBothLanguages() {
        for (LevenshteinSettings.Language language : LevenshteinSettings.Language.values()) {
            LevenshteinSettings.setLanguage(language);
            W<Object> calls = ClassWrapperTest.fixture("Calls", "public static");
            MethodWrapper<Object, Double> divide =
                    new MethodWrapper<>(calls, "divide", double.class, new Class<?>[]{double.class, double.class}, "public");
            ConstructorWrapper<Object> ctor = new ConstructorWrapper<>(calls, new Class<?>[]{String[].class}, "public");
            W<Object> critical = ClassWrapperTest.classFixture("CriticalCtors", "public static");
            ConstructorWrapper<Object> recursive = new ConstructorWrapper<>(critical, new Class<?>[]{int.class}, "public");
            W<Object> throwingDefault = ClassWrapperTest.classFixture("ThrowingDefaultCtor", "public static");

            List<Throwable> failures = List.of(
                    catchThrowable(() -> divide.invoke(1.0, 0.0)),
                    catchThrowable(() -> divide.invokeExpectingException(IllegalStateException.class, null, 1.0, 0.0)),
                    catchThrowable(() -> divide.invokeExpectingException(ArithmeticException.class, null, 4.0, 2.0)),
                    catchThrowable(() -> ctor.invoke((Object) new String[0])),
                    catchThrowable(() -> ctor.invokeExpectingException(IllegalStateException.class, (Object) new String[0])),
                    catchThrowable(() -> recursive.invoke(3)),
                    catchThrowable(throwingDefault::newObj));
            String method = language == LevenshteinSettings.Language.ENGLISH ? "Method:" : "Methode:";
            String constructor = language == LevenshteinSettings.Language.ENGLISH ? "Constructor:" : "Konstruktor:";
            String actual = language == LevenshteinSettings.Language.ENGLISH ? "Actual:" : "Tatsächlich:";
            for (Throwable failure : failures) {
                assertThat(failure).isInstanceOf(AssertionError.class).hasNoCause();
                assertThat(failure.getMessage())
                        .satisfiesAnyOf(m -> assertThat(m).startsWith(method), m -> assertThat(m).startsWith(constructor))
                        .contains("\n" + actual)
                        .doesNotContain("\tat ")
                        .doesNotContain("Caused by")
                        .doesNotContain("Exception in");
            }
            assertThat(failures.get(5).getMessage()).contains(language == LevenshteinSettings.Language.ENGLISH
                    ? "endless recursion" : "endlose Rekursion");
        }
    }

    private static Object recurse() {
        return recurse();
    }
}
