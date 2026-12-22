package io.github.valentinherrmann.levenshtein;

import static io.github.valentinherrmann.levenshtein.WrapperProperty.Existence.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.valentinherrmann.levenshtein.fixtures.TypeFixtures;
import io.github.valentinherrmann.levenshtein.ClassWrapperTest.W;
import io.github.valentinherrmann.levenshtein.fixtures.ClassFixtures;
import io.github.valentinherrmann.levenshtein.fixtures.Fixtures;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link ConstructorWrapper}: lookup, invocation, expected exceptions and reports.
 */
class ConstructorWrapperTest {

    private static W<Object> classFixture(String simpleName, String... modifiers) {
        return ClassWrapperTest.classFixture(simpleName, modifiers);
    }

    private static ConstructorWrapper<Object> ctor(W<Object> parent, String modifiers, Class<?>... paramTypes) {
        return new ConstructorWrapper<>(parent, paramTypes, modifiers);
    }

    @BeforeEach
    void english() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
    }

    @AfterEach
    void resetSettings() {
        LevenshteinSettings.reset();
    }

    @Nested
    class Lookup {

        @Test
        void nullParameterTypesMeanNoParameters() {
            W<Object> ctors = ClassWrapperTest.fixture("Ctors", "public static");
            ConstructorWrapper<Object> c = new ConstructorWrapper<>(ctors, (Class<?>[]) null, "private");
            assertThat(c.getOverallExistence()).isEqualTo(EXACT);
            assertThat(c.getParamTypes()).isEmpty();
            assertThat(((Fixtures.Ctors) c.invoke()).how).isEqualTo("private");
        }

        @Test
        void constructorOfMissingClassIsMissing() {
            W<Object> ghost = classFixture("DoesNotExist", "public");
            ConstructorWrapper<Object> c = ctor(ghost, "public", int.class);
            assertThatCode(c::getOverallExistence).doesNotThrowAnyException();
            assertThat(c.getOverallExistence()).isEqualTo(MISSING);
            assertThat(c.actualToString()).isEqualTo("<missing>");
            assertThat(c.getActualParamTypes()).containsExactly(int.class);
            assertThatThrownBy(() -> c.invoke(1))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("Constructor public ClassFixtures$DoesNotExist(int) in class ClassFixtures$DoesNotExist is not implemented");
        }

        @Test
        void primitiveWrapperPairIsCloserThanNumericDeviations() {
            ConstructorWrapper<Object> c = ctor(classFixture("Overloads", "public static"), "public", int.class);
            assertThat(c.getOverallExistence()).isEqualTo(DEVIATES);
            assertThat(c.getActualParamTypes()).containsExactly(Integer.class);
            assertThat(((ClassFixtures.Overloads) c.invoke(7)).chosen).isEqualTo("Integer");
        }

        @Test
        void exactConstructorIsPreferredAndNumericDeviationsAreFound() {
            W<Object> garage = classFixture("Garage", "public static");
            ConstructorWrapper<Object> exact = ctor(garage, "public", int.class, String.class);
            assertThat(exact.getOverallExistence()).isEqualTo(EXACT);
            assertThat(((ClassFixtures.Garage) exact.invoke(3, "G")).chosen).isEqualTo("G3");

            ConstructorWrapper<Object> wrapper = ctor(garage, "public", Integer.class, String.class);
            assertThat(wrapper.getOverallExistence()).isEqualTo(DEVIATES);
            assertThat(wrapper.getActualParamTypes()).containsExactly(int.class, String.class);

            ConstructorWrapper<Object> numeric = ctor(garage, "protected", long.class);
            assertThat(numeric.getOverallExistence()).isEqualTo(DEVIATES);
            assertThat(numeric.getActualParamTypes()).containsExactly(Integer.class);
            assertThat(((ClassFixtures.Garage) numeric.invoke(5L)).chosen).isEqualTo("Integer 5");

            assertThat(ctor(garage, "public", String.class, int.class).getOverallExistence()).isEqualTo(MISSING);
            assertThat(ctor(garage, "public", boolean.class).getOverallExistence()).isEqualTo(MISSING);
        }

        @Test
        void constructorWithOtherParameterTypesIsReportedAsDeviation() {
            W<Object> garage = classFixture("Garage", "public static");
            ConstructorWrapper<Object> swapped = ctor(garage, "public", String.class, int.class);
            assertThat(swapped.getOverallExistence()).isEqualTo(MISSING); // not usable in behaviour tests
            assertThat(swapped.toString())
                    .contains("DEVIATION in ClassFixtures$Garage")
                    .contains("public ClassFixtures$Garage(String, int)")
                    .contains("public ClassFixtures$Garage(int, String)")
                    .contains("type does not match");
            assertThat(ctor(garage, "public", String.class, int.class, int.class).toString()).contains("MISSING in");
        }

        @Test
        void actualParameterTypesTriggerTheLookup() {
            ConstructorWrapper<Object> c = ctor(classFixture("Overloads", "public static"), "public", int.class);
            assertThat(c.getActualParamTypes()).containsExactly(Integer.class); // first call on a fresh wrapper
        }

        @Test
        void expectedParameterTypesAreACopy() {
            Class<?>[] types = {int.class};
            ConstructorWrapper<Object> c = ctor(classFixture("Overloads", "public static"), "public", types);
            types[0] = String.class;
            assertThat(c.getParamTypes()).containsExactly(int.class);
            c.getParamTypes()[0] = String.class;
            assertThat(c.getParamTypes()).containsExactly(int.class);
        }
    }

    @Nested
    class Invocation {

        private final W<Object> critical = classFixture("CriticalCtors", "public static");

        @Test
        void assertionErrorOfTheStudentGetsTheArguments() {
            assertThatThrownBy(() -> ctor(critical, "public", String.class).invoke("x"))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("student assertion x")
                    .hasMessageContaining("Input:       \"x\"")
                    .hasNoCause();
        }

        @Test
        void stackOverflowIsReportedWithARecursionHint() {
            assertThatThrownBy(() -> ctor(critical, "public", int.class).invoke(3))
                    .isInstanceOf(AssertionError.class)
                    .hasNoCause()
                    .hasMessageContaining("Actual:      StackOverflowError: too deep 3")
                    .hasMessageEndingWith("Hint: a StackOverflowError usually means endless recursion (a method keeps calling itself).");
            assertThatThrownBy(() -> ctor(critical, "public", int.class).invokeExpectingException(IllegalStateException.class, 3))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("Expected:    IllegalStateException is thrown")
                    .hasMessageContaining("Actual:      StackOverflowError: too deep 3");
        }

        @Test
        void outOfMemoryIsReportedWithAHint() {
            assertThatThrownBy(() -> ctor(critical, "public", long.class).invoke(7L))
                    .isInstanceOf(AssertionError.class)
                    .hasNoCause()
                    .hasMessageContaining("Input:       7")
                    .hasMessageContaining("Actual:      OutOfMemoryError: too big 7")
                    .hasMessageEndingWith("Hint: an OutOfMemoryError usually means that a loop keeps making a String or a list bigger and never ends.");
            assertThatThrownBy(() -> ctor(critical, "public", long.class).invokeExpectingException(IllegalStateException.class, 7L))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("Expected:    IllegalStateException is thrown")
                    .hasMessageContaining("Actual:      OutOfMemoryError: too big 7")
                    .hasMessageContaining("Hint: an OutOfMemoryError");
        }

        @Test
        void otherExceptionTypeThanExpectedFails() {
            W<Object> calls = ClassWrapperTest.fixture("Calls", "public static");
            ConstructorWrapper<Object> c = ctor(calls, "public", String[].class);
            assertThatThrownBy(() -> c.invokeExpectingException(IllegalStateException.class, (Object) new String[0]))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("Expected:    IllegalStateException is thrown")
                    .hasMessageContaining("Actual:      IllegalArgumentException: no names");
            assertThat(c.invokeExpectingException(RuntimeException.class, (Object) new String[0]))
                    .isInstanceOf(IllegalArgumentException.class); // subclasses are accepted
            assertThatThrownBy(() -> c.invokeExpectingException(IllegalArgumentException.class, (Object) new String[]{"a"}))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("Input:       [\"a\"]")
                    .hasMessageEndingWith("Actual:      no exception was thrown"); // no generated subclass
        }

        @Test
        void finalClassIsCalledDirectly() {
            W<Object> finalCar = ClassWrapperTest.fixture("FinalCar", "public static final");
            ConstructorWrapper<Object> c = ctor(finalCar, "public", String.class);
            assertThatThrownBy(() -> c.invokeExpectingException(IllegalArgumentException.class, "BMW"))
                    .isInstanceOf(AssertionError.class)
                    .hasMessage("""
                            Constructor: Fixtures$FinalCar(String)
                            Input:       "BMW"
                            Expected:    IllegalArgumentException is thrown
                            Actual:      no exception was thrown""");
        }

        @Test
        void expectedExceptionOfAbstractClassConstructorIsReturned() {
            W<Object> validating = classFixture("AbstractValidating", "public static abstract");
            ConstructorWrapper<Object> c = ctor(validating, "protected", int.class);
            IllegalArgumentException e = c.invokeExpectingException(IllegalArgumentException.class, -1);
            assertThat(e).hasMessage("negative: -1");
            assertThatThrownBy(() -> c.invokeExpectingException(IllegalArgumentException.class, 4))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageEndingWith("Actual:      no exception was thrown")
                    .hasMessageNotContaining("ByteBuddy")
                    .hasMessageContaining("Input:       4");
            // invoke still reports the exception as a failure
            assertThatThrownBy(() -> c.invoke(-1))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("negative: -1");
            assertThat(c.invoke(4)).isInstanceOf(ClassFixtures.AbstractValidating.class);
        }

        @Test
        void privateConstructorOfAbstractClassRuns() {
            W<Object> utility = classFixture("AbstractUtility", "public static abstract");
            assertThat(ctor(utility, "private").invokeExpectingException(UnsupportedOperationException.class))
                    .hasMessage("utility");
            W<Object> silent = classFixture("AbstractSilentUtility", "public static abstract");
            assertThatThrownBy(() -> ctor(silent, "private").invokeExpectingException(UnsupportedOperationException.class))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageEndingWith("Actual:      no exception was thrown")
                    .hasMessageNotContaining("ByteBuddy");
        }
    }

    @Nested
    class Reports {

        @Test
        void expectedAndActualSignatures() {
            ConstructorWrapper<Object> c = ctor(classFixture("Overloads", "public static"), "public", int.class);
            assertThat(c.expectedToString()).isEqualTo("public ClassFixtures$Overloads(int)");
            assertThat(c.actualToString()).isEqualTo("public ClassFixtures$Overloads(Integer)");
            assertThat(c.toString()).contains("public ClassFixtures$Overloads(int)").contains("public ClassFixtures$Overloads(Integer)");

            ConstructorWrapper<Object> twoParams = ctor(classFixture("Garage", "public static"), "public", int.class, String.class);
            assertThat(twoParams.toString()).isEqualTo("public ClassFixtures$Garage(int, String)");
        }

        @Test
        void noModifiersAndNoParameters() {
            ConstructorWrapper<Object> c = new ConstructorWrapper<>(classFixture("Gear", "public static"), "");
            assertThat(c.expectedToString()).isEqualTo("ClassFixtures$Gear()");
            assertThat(c.actualToString()).isEqualTo("public ClassFixtures$Gear()");
        }
    }

    /** #53 and #56: more general parameter types, arrays of the wrapper type. */
    @Nested
    class DeviatingTypes {

        private static final TypeFixtures.Forward FORWARD = new TypeFixtures.Forward();

        private final W<Object> overloads = new W<>("TypeFixtures$Overloads", "public static");

        private String chosen(ConstructorWrapper<Object> c, Object... args) {
            return ((TypeFixtures.Overloads) c.invoke(args)).chosen;
        }

        @Test
        void moreGeneralParameterDeviatesAndIsUsed() {
            W<Object> defender = new W<>("TypeFixtures$Defender", "public static");
            ConstructorWrapper<Object> c = ctor(defender, "public", double.class, TypeFixtures.Forward.class);
            assertThat(c.getOverallExistence()).isEqualTo(DEVIATES);
            assertThat(c.toString())
                    .contains("DEVIATION in TypeFixtures$Defender")
                    .contains("(double, Forward)")
                    .contains("(double, Object)")
                    .doesNotContain("type does not match");
            TypeFixtures.Defender d = (TypeFixtures.Defender) c.invoke(2.5, FORWARD);
            assertThat(d.price).isEqualTo(2.5);
            assertThat(d.rival).isSameAs(FORWARD);
        }

        @Test
        void numberForAMoreGeneralParameterHasTheExpectedType() {
            W<Object> defender = new W<>("TypeFixtures$Defender", "public static");
            ConstructorWrapper<Object> c = ctor(defender, "public", double.class);
            assertThat(((TypeFixtures.Defender) c.invoke(3)).price).isEqualTo(3.0); // (Double) Integer would fail
            assertThatThrownBy(() -> c.invokeExpectingException(ClassCastException.class, 3)) // no exception
                    .isInstanceOf(AssertionError.class).hasMessageContaining("no exception was thrown");
        }

        @Test
        void closestConstructorWins() {
            assertThat(chosen(ctor(overloads, "public", TypeFixtures.Forward.class), FORWARD)).isEqualTo("Player");
            assertThat(chosen(ctor(overloads, "public", String.class), "x")).isEqualTo("Object");
            // boxing before a more general type, also in sum; an array of the wrapper type before a more general type
            assertThat(chosen(ctor(overloads, "public", TypeFixtures.Forward.class, int.class), FORWARD, 1)).isEqualTo("Forward, Integer");
            assertThat(chosen(ctor(overloads, "public", int.class, boolean[].class), 1, new boolean[0])).isEqualTo("int, Boolean[]");
        }

        @Test
        void narrowerParameterIsStillMissing() {
            assertThat(ctor(overloads, "public", int.class, Object.class).getOverallExistence()).isEqualTo(MISSING);
        }

        @Test
        void innerClassWithAMoreGeneralParameter() {
            W<Object> captain = new W<>("TypeFixtures$Team$Captain", "public static");
            ConstructorWrapper<Object> c = ctor(captain, "public", TypeFixtures.Forward.class);
            assertThat(c.getOverallExistence()).isEqualTo(DEVIATES);
            assertThat(((TypeFixtures.Team.Captain) c.invoke(FORWARD)).chosen).isEqualTo("Object");
        }

        @Test
        void outerInstanceDoesNotStandForAnExpectedParameter() {
            W<Object> coach = new W<>("TypeFixtures$Team$Coach", "public static");
            assertThat(ctor(coach, "public", TypeFixtures.Team.YouthTeam.class).getOverallExistence()).isEqualTo(MISSING);
            // expected as it is compiled
            assertThat(ctor(coach, "public", TypeFixtures.Team.class).getOverallExistence()).isEqualTo(EXACT);
            assertThat(ctor(coach, "public").getOverallExistence()).isEqualTo(EXACT);
            assertThat(ctor(coach, "public", TypeFixtures.Team.class, int.class).getOverallExistence()).isEqualTo(DEVIATES);
        }

        @Test
        void missingClassAsParameterOfAnInnerClassIsMissing() {
            W<Object> captain = new W<>("TypeFixtures$Team$Captain", "public static");
            ConstructorWrapper<Object> c = new ConstructorWrapper<>(captain,
                    new Object[]{ClassWrapper.reference("Nothing", "nowhere")}, "public");
            assertThat(c.getOverallExistence()).isEqualTo(MISSING);
        }

        @Test
        void changesOfAConvertedArrayReachTheTest() {
            ConstructorWrapper<Object> sorted = ctor(new W<>("TypeFixtures$Sorted", "public static"), "public", int[].class);
            assertThat(sorted.getOverallExistence()).isEqualTo(DEVIATES);
            int[] values = {3, 1, 2};
            sorted.invoke((Object) values);
            assertThat(values).containsExactly(1, 2, 3);
            int[] again = {2, 1};
            assertThatThrownBy(() -> sorted.invokeExpectingException(IllegalStateException.class, (Object) again))
                    .hasMessageContaining("no exception was thrown");
            assertThat(again).containsExactly(1, 2);
            assertThat(sorted.invokeExpectingException(IllegalArgumentException.class, (Object) new int[0])).hasMessage("empty");

            // a null in the array is no exception of the student
            assertThatThrownBy(() -> sorted.invokeExpectingException(AssertionError.class, (Object) new int[]{1}))
                    .hasMessageContaining("Input:       [1]").hasMessageEndingWith("no exception was thrown");
            // for tests about copies of arrays: the type the student declared
            assertThat(sorted.getActualParamTypes()).containsExactly(Integer[].class);

            ConstructorWrapper<Object> inAbstractClass =
                    ctor(new W<>("TypeFixtures$AbstractSorted", "public static abstract"), "protected", int[].class);
            int[] third = {5, 4};
            inAbstractClass.invoke((Object) third);
            assertThat(third).containsExactly(4, 5);
        }

        @Test
        void nullElementForAPrimitiveArrayFailsReadably() {
            ConstructorWrapper<Object> c = ctor(overloads, "public", Integer.class, boolean[].class);
            assertThat(c.getOverallExistence()).isEqualTo(DEVIATES);
            W<Object> outcomes = new W<>("CallFixtures$Outcomes", "public static");
            MethodWrapper<Object, Integer> count = new MethodWrapper<>(outcomes, "countOrMinusOne", int.class,
                    new Class<?>[]{Integer[].class}, "public");
            assertThatThrownBy(() -> count.invokeOnSpecificObject(outcomes.newObjWithoutConstructor(), (Object) new Integer[]{1, null}))
                    .isInstanceOf(AssertionError.class)
                    .hasMessage("""
                            Method:   countOrMinusOne(int[])
                            Input:    [1, null]
                            Actual:   Argument 1 ([1, null]) does not fit the parameter type int[] of public int countOrMinusOne(int[]).""");
        }
    }
}
