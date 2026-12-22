package io.github.valentinherrmann.levenshtein;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.valentinherrmann.levenshtein.fixtures.TypeFixtures;
import io.github.valentinherrmann.levenshtein.fixtures.BaseFixtures;
import io.github.valentinherrmann.levenshtein.fixtures.Fixtures;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link GettersSettersTest}: sample values, argument checks and the subtests.
 */
class GettersSettersTestTest {

    private final TestClassWrapper<Object> w = TestClassWrapper.base("GettersSetters", "public", "static");

    private <V> AttributeWrapper<Object, V> attribute(String name, Class<V> type) {
        return new AttributeWrapper<>(w, name, type, "private");
    }

    private MethodWrapper<Object, ?> getter(String name, Class<?> type) {
        return new MethodWrapper<>(w, name, type, "public");
    }

    private MethodWrapper<Object, Void> setter(String name, Class<?> type) {
        return new MethodWrapper<>(w, name, void.class, new Class<?>[]{type}, "public");
    }

    private String failure(Runnable test) {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        AssertionError e = org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class, test::run);
        return e.getMessage();
    }

    @BeforeEach
    @AfterEach
    void reset() {
        LevenshteinSettings.reset();
        BaseFixtures.GettersSetters.SET.clear();
    }

    @Nested
    class GeneratedSamples {

        @Test
        void fiveValuesOfTheTypeFirstNotTheDefault() {
            assertThat(GettersSettersTest.generateSamples(int.class)).containsExactly(7, -3, 42, 1, 0);
            assertThat(GettersSettersTest.generateSamples(long.class)).containsExactly(7L, -3L, 42L, 1L, 0L);
            assertThat(GettersSettersTest.generateSamples(short.class))
                    .containsExactly((short) 7, (short) -3, (short) 42, (short) 1, (short) 0);
            assertThat(GettersSettersTest.generateSamples(byte.class))
                    .containsExactly((byte) 7, (byte) -3, (byte) 42, (byte) 1, (byte) 0);
            assertThat(GettersSettersTest.generateSamples(double.class)).containsExactly(2.5, -1.25, 42.0, 0.5, 0.0);
            assertThat(GettersSettersTest.generateSamples(float.class)).containsExactly(2.5f, -1.25f, 42.0f, 0.5f, 0.0f);
            assertThat(GettersSettersTest.generateSamples(char.class)).containsExactly('a', 'Z', '7', 'x', '_');
            assertThat(GettersSettersTest.generateSamples(boolean.class)).containsExactly(true, false, true, false, true);
        }

        @Test
        void referenceTypesAdditionallyGetNull() {
            assertThat(GettersSettersTest.generateSamples(Integer.class)).containsExactly(7, -3, 42, 1, 0, null);
            assertThat(GettersSettersTest.generateSamples(Boolean.class)).hasSize(6).endsWith((Object) null);
            assertThat(GettersSettersTest.generateSamples(String.class))
                    .containsExactly("Alpha", "beta", "", "Gamma 42", "x", null);
        }

        @Test
        void enumConstantsAreCycled() {
            assertThat(GettersSettersTest.generateSamples(Fixtures.Color.class)).containsExactly(
                    Fixtures.Color.RED, Fixtures.Color.GREEN, Fixtures.Color.RED, Fixtures.Color.GREEN, Fixtures.Color.RED, null);
            List<Object> all = new ArrayList<>(Arrays.asList(BaseFixtures.Weekday.values()));
            all.add(null);
            assertThat(GettersSettersTest.generateSamples(BaseFixtures.Weekday.class)).containsExactlyElementsOf(all);
        }

        @Test
        void otherTypesGetNoSamples() {
            assertThat(GettersSettersTest.generateSamples(Object.class)).isNull();
            assertThat(GettersSettersTest.generateSamples(int[].class)).isNull();
            assertThat(GettersSettersTest.generateSamples(BaseFixtures.Empty.class)).isNull();
            assertThat(GettersSettersTest.generateSamples(null)).isNull();
        }

        @Test
        void samplesOfAnotherStudentTypeAreUsedIfTheExpectedOnesDoNotFit() {
            // expected int; field float, getter and setter char: -3 does not fit into a char, 2.5f not into an int
            assertThatCode(() -> w.testGettersSetters(attribute("level", int.class),
                    getter("getLevel", int.class), setter("setLevel", int.class))).doesNotThrowAnyException();
            assertThat(BaseFixtures.GettersSetters.SET).containsOnly('a', 'Z', '7', 'x', '_');
        }

        @Test
        void nullIsUsedForReferenceTypesWithNumericDeviation() {
            // expected Integer, student Long: null fits as well
            assertThatCode(() -> w.testGettersSetters(attribute("total", Integer.class),
                    getter("getTotal", Integer.class), setter("setTotal", Integer.class))).doesNotThrowAnyException();
            assertThat(BaseFixtures.GettersSetters.SET).containsOnly(7L, -3L, 42L, 1L, 0L, null).contains((Object) null);
        }

        @Test
        void deviatingGetterOrSetterTypeIsConsidered() {
            assertThatCode(() -> w.testGettersSetters(attribute("code", int.class),
                    getter("getCode", int.class), setter("setCode", int.class))).doesNotThrowAnyException();
            assertThatCode(() -> w.testGettersSetters(attribute("key", int.class),
                    getter("getKey", int.class), setter("setKey", int.class))).doesNotThrowAnyException();
        }

        @Test
        void nullIsNotUsedIfOneOfTheStudentTypesIsPrimitive() {
            assertThatCode(() -> w.testGettersSetters(attribute("count", Integer.class),
                    getter("getCount", Integer.class), setter("setCount", Integer.class))).doesNotThrowAnyException();
            assertThatCode(() -> w.testGettersSetters(attribute("amount", Integer.class),
                    getter("getAmount", Integer.class), setter("setAmount", Integer.class))).doesNotThrowAnyException();
            assertThatCode(() -> w.testGettersSetters(attribute("number", Integer.class),
                    getter("getNumber", Integer.class), setter("setNumber", Integer.class))).doesNotThrowAnyException();
        }
    }

    @Nested
    class Misuse {

        private final AttributeWrapper<Object, Integer> plain = attribute("plain", int.class);

        @Test
        void attributeIsRequired() {
            assertThatThrownBy(() -> w.testGettersSetters(null, getter("getPlain", int.class)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("needs an attribute wrapper");
        }

        @Test
        void getterOrSetterIsRequired() {
            assertThatThrownBy(() -> w.testGettersSetters(plain, (MethodWrapper<?, ?>[]) null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("needs a getter (no parameters) and/or a setter");
        }

        @Test
        void nullWrapperIsRejected() {
            assertThatThrownBy(() -> w.testGettersSetters(plain, getter("getPlain", int.class), null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageEndingWith("but got null");
        }

        @Test
        void surplusWrapperIsNamed() {
            MethodWrapper<Object, Void> twoParams = new MethodWrapper<>(w, "setPlain", void.class,
                    new Class<?>[]{int.class, int.class}, "public");
            assertThatThrownBy(() -> w.testGettersSetters(plain, twoParams))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageEndingWith("but got " + twoParams.expectedToString());
            MethodWrapper<Object, Void> secondSetter = setter("setPlain", int.class);
            assertThatThrownBy(() -> w.testGettersSetters(plain, setter("setPlain", int.class), secondSetter))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageEndingWith("but got " + secondSetter.expectedToString());
        }

        @Test
        void usableSampleValuesAreRequired() {
            assertThatThrownBy(() -> w.testGettersSetters(plain, List.of(), setter("setPlain", int.class)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("at least one (usable) sample value");
            List<Object> onlyNull = new ArrayList<>();
            onlyNull.add(null);
            assertThatThrownBy(() -> w.testGettersSetters(plain, onlyNull, setter("setPlain", int.class)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("at least one (usable) sample value");
        }

        @Test
        void nullSampleIsDroppedForPrimitives() {
            List<Object> withNull = new ArrayList<>(List.of(3, 4));
            withNull.add(null);
            assertThatCode(() -> w.testGettersSetters(plain, withNull, getter("getPlain", int.class), setter("setPlain", int.class)))
                    .doesNotThrowAnyException();
        }

        @Test
        void sampleThatDoesNotFitTheSetterFailsItsCase() {
            String message = failure(() -> w.testGettersSetters(plain, List.of(3, 2.5), setter("setPlain", int.class)));
            assertThat(message)
                    .startsWith("Method:   setPlain(int)\n")
                    .contains("\nInput:    setPlain(2.50)\n")
                    .contains("\nActual:   Argument 1 (2.5) does not fit the parameter type int of public void setPlain(int).")
                    .contains("(1 of 2 cases failed)")
                    .doesNotContain("threw an exception");
        }

        @Test
        void sampleThatDoesNotFitFailsEverySetterCase() {
            String message = failure(() -> w.testGettersSetters(plain, List.of(3, 2.5), getter("getPlain", int.class),
                    setter("setPlain", int.class)));
            assertThat(message).startsWith("Method:   setPlain(int)\n").endsWith("\n(3 of 6 cases failed)");
        }

        @Test
        void sampleThatDoesNotFitTheAttributeFailsItsCase() {
            String message = failure(() -> w.testGettersSetters(plain, List.of(3, 2.5), getter("getPlain", int.class)));
            assertThat(message)
                    .startsWith("Method:   getPlain()\n")
                    .contains("\nInput:    plain = 2.50\n")
                    .contains("\nActual:   The value 2.5 does not fit the type int of attribute plain in BaseFixtures$GettersSetters.")
                    .contains("(1 of 2 cases failed)");
        }
    }

    /** Texts of a {@link StringBuilder} are compared by content, although its {@code equals} compares identity. */
    @Nested
    class Texts {

        private List<StringBuilder> samples() {
            return List.of(new StringBuilder("Alpha"), new StringBuilder("beta"), new StringBuilder());
        }

        private void test(String name, Class<?> type) {
            String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            w.testGettersSetters(attribute(name, type), samples(), getter("get" + suffix, type), setter("set" + suffix, type));
        }

        /** The setter must not accept an empty text. */
        private void testNotEmpty(String name) {
            String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            w.testGettersSetters(attribute(name, StringBuilder.class), samples(), (StringBuilder s) -> !s.isEmpty(),
                    getter("get" + suffix, StringBuilder.class), setter("set" + suffix, StringBuilder.class));
        }

        @Test
        void copiesAreAccepted() {
            assertThatCode(() -> test("motto", StringBuilder.class)).doesNotThrowAnyException();
            assertThatCode(() -> test("refrain", StringBuilder.class)).doesNotThrowAnyException();
            assertThatCode(() -> test("verse", CharSequence.class)).doesNotThrowAnyException();
        }

        @Test
        void copiesAreRejectedIfTheSameObjectIsRequired() {
            LevenshteinSettings.setGettersSettersRequireSameObject(true);
            assertThat(failure(() -> test("motto", StringBuilder.class)))
                    .contains("Expected: \"Alpha\"\nActual:   \"Alpha\"\n(9 of 9 cases failed)\nHint: Expected and Actual are different objects");
            // also if only one of the two is a String
            assertThat(failure(() -> test("verse", CharSequence.class)))
                    .contains("Expected: \"Alpha\"\nActual:   \"Alpha\"\n(6 of 9 cases failed)\nHint: Expected and Actual are different objects");
            assertThatCode(() -> testNotEmpty("chorus")).doesNotThrowAnyException();
            // also a copy of the kept text
            assertThat(failure(() -> testNotEmpty("psalm"))).contains("(6 of 9 cases failed)");
        }

        @Test
        void theRuleItself() {
            StringBuilder ab = new StringBuilder("ab");
            assertThat(GettersSettersTest.same(ab, new StringBuilder("ab"))).isTrue();
            assertThat(GettersSettersTest.same(ab, "ab")).isTrue();
            assertThat(GettersSettersTest.same(ab, null)).isFalse();
            LevenshteinSettings.setGettersSettersRequireSameObject(true);
            assertThat(GettersSettersTest.same(ab, ab)).isTrue();
            assertThat(GettersSettersTest.same(ab, new StringBuilder("ab"))).isFalse();
            assertThat(GettersSettersTest.same(ab, "ab")).isFalse();
            assertThat(GettersSettersTest.same("ab", ab)).isFalse();
            assertThat(GettersSettersTest.same("ab", new String("ab"))).isTrue();
            assertThat(GettersSettersTest.same(null, null)).isTrue();
            assertThat(GettersSettersTest.same(ab, null)).isFalse();
            assertThat(GettersSettersTest.same("ab", null)).isFalse();
        }

        @Test
        void otherTextFailsWithoutTheObjectHint() {
            assertThat(failure(() -> w.testGettersSetters(attribute("banner", StringBuilder.class), samples(),
                    getter("getBanner", StringBuilder.class)))).isEqualTo("""
                    Method:   getBanner()
                    Scenario: attribute -> getter, attribute banner
                    Input:    banner = "Alpha"
                    Expected: "Alpha"
                    Actual:   ""
                    (2 of 3 cases failed)""");
        }

        @Test
        void invalidTextWrittenInPlaceIsNotUnchanged() {
            assertThat(failure(() -> testNotEmpty("refrain"))).isEqualTo("""
                    Method:   setRefrain(StringBuilder)
                    Scenario: setter -> attribute, attribute refrain
                    Input:    setRefrain("")
                    Expected: value rejected (unchanged "beta" or exception)
                    Actual:   ""
                    (2 of 9 cases failed)""");
            assertThatCode(() -> testNotEmpty("chorus")).doesNotThrowAnyException();
        }

        @Test
        void invalidTextWrittenInPlaceIsNotUnchangedIfTheSameObjectIsRequired() {
            LevenshteinSettings.setGettersSettersRequireSameObject(true);
            assertThat(failure(() -> testNotEmpty("sonnet"))).isEqualTo("""
                    Method:   setSonnet(StringBuilder)
                    Scenario: setter -> attribute, attribute sonnet
                    Input:    setSonnet("")
                    Expected: value rejected (unchanged "beta" or exception)
                    Actual:   ""
                    (2 of 9 cases failed)""");
        }

        @Test
        void setterThatChangesItsArgumentFails() {
            assertThat(failure(() -> test("chant", StringBuilder.class))).isEqualTo("""
                    Method:   setChant(StringBuilder)
                    Scenario: setter -> attribute, attribute chant
                    Input:    setChant("Alpha")
                    Expected: "Alpha"
                    Actual:   "Alpha!"
                    (6 of 9 cases failed)""");
            assertThat(failure(() -> w.testGettersSetters(attribute("hymn", StringBuffer.class),
                    List.of(new StringBuffer("Alpha"), new StringBuffer("beta")), setter("setHymn", StringBuffer.class))))
                    .contains("Expected: \"Alpha\"\nActual:   \"Alpha!\"\n(2 of 2 cases failed)");
        }

        @Test
        void getterThatChangesTheAttributeFails() {
            assertThat(failure(() -> w.testGettersSetters(attribute("jingle", StringBuilder.class), samples(),
                    getter("getJingle", StringBuilder.class)))).isEqualTo("""
                    Method:   getJingle()
                    Scenario: attribute -> getter, attribute jingle
                    Input:    jingle = "Alpha"
                    Expected: "Alpha"
                    Actual:   "Alpha!"
                    (3 of 3 cases failed)""");
            assertThat(failure(() -> w.testGettersSetters(
                    new AttributeWrapper<>(w, "echo", StringBuilder.class, "private final"),
                    getter("getEcho", StringBuilder.class)))).isEqualTo("""
                    Method:   getEcho()
                    Scenario: attribute -> getter, attribute echo
                    Input:    echo = "start"
                    Expected: "start"
                    Actual:   "start!\"""");
        }

        @Test
        void laterChangesOfAStoredTextDoNotChangeTheSamples() {
            List<StringBuilder> samples = samples();
            assertThatCode(() -> w.testGettersSetters(attribute("ballad", StringBuilder.class), samples,
                    getter("getBallad", StringBuilder.class), setter("setBallad", StringBuilder.class)))
                    .doesNotThrowAnyException();
            assertThat(samples).extracting(StringBuilder::toString).containsExactly("Alpha", "beta", "");
            assertThatCode(() -> w.testGettersSetters(
                    new AttributeWrapper<>(w, "slogan", StringBuilder.class, "private static"), samples,
                    new MethodWrapper<>(w, "getSlogan", StringBuilder.class, "public static"),
                    new MethodWrapper<>(w, "setSlogan", void.class, new Class<?>[]{StringBuilder.class}, "public static")))
                    .doesNotThrowAnyException();
            assertThat(samples).extracting(StringBuilder::toString).containsExactly("Alpha", "beta", "");
        }

        @Test
        void invalidTextLikeTheOldOneIsNotUnchangedInAnotherObject() {
            List<StringBuilder> emptyFirst = List.of(new StringBuilder(), new StringBuilder("beta"));
            assertThat(failure(() -> w.testGettersSetters(attribute("anthem", StringBuilder.class), emptyFirst,
                    (StringBuilder s) -> !s.isEmpty(), getter("getAnthem", StringBuilder.class),
                    setter("setAnthem", StringBuilder.class)))).isEqualTo("""
                    Method:   setAnthem(StringBuilder)
                    Scenario: setter -> attribute, attribute anthem
                    Input:    setAnthem("")
                    Expected: value rejected (unchanged "" or exception)
                    Actual:   ""
                    (1 of 6 cases failed)""");
        }
    }

    @Nested
    class Subtests {

        @Test
        void exceptionOfAValidSetterCallIsReported() {
            String message = failure(() -> w.testGettersSetters(attribute("broken", int.class),
                    getter("getBroken", int.class), setter("setBroken", int.class)));
            assertThat(message).isEqualTo("""
                    Method:   setBroken(int)
                    Scenario: setter -> attribute, attribute broken
                    Input:    setBroken(7)
                    Expected: 7
                    Actual:   IllegalStateException: nope
                    (10 of 15 cases failed)""");
        }

        @Test
        void exceptionOfTheGetterIsReportedInGermanWithoutCause() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.DEUTSCH);
            AssertionError e = org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class,
                    () -> w.testGettersSetters(attribute("fragile", int.class),
                            getter("getFragile", int.class), setter("setFragile", int.class)));
            // setter -> attribute passes (5 cases), attribute -> getter and setter -> getter fail 5 times each
            assertThat(e).hasNoCause().hasMessage("""
                    Methode:     getFragile()
                    Szenario:    Attribut -> Getter, Attribut fragile
                    Eingabe:     fragile = 7
                    Erwartet:    7
                    Tatsächlich: UnsupportedOperationException: later
                    (10 von 15 Fällen fehlgeschlagen)""");
        }

        @Test
        void assertionErrorOfTheStudentIsOneFailedCase() {
            String message = failure(() -> w.testGettersSetters(attribute("checked", int.class),
                    getter("getChecked", int.class), setter("setChecked", int.class)));
            // -3 fails in setter -> attribute and setter -> getter; the other subtests and cases still run
            assertThat(message).isEqualTo("""
                    Method:   setChecked(int)
                    Scenario: setter -> attribute, attribute checked
                    Input:    setChecked(-3)
                    Expected: -3
                    Actual:   AssertionError: no negatives
                    (2 of 15 cases failed)""");
        }

        @Test
        void assertionErrorOfAnotherThreadIsOneFailedCase() {
            String message = failure(() -> w.testGettersSetters(attribute("pooled", int.class),
                    getter("getPooled", int.class), setter("setPooled", int.class)));
            assertThat(message).isEqualTo("""
                    Method:   setPooled(int)
                    Scenario: setter -> attribute, attribute pooled
                    Input:    setPooled(-3)
                    Expected: -3
                    Actual:   CompletionException: AssertionError: no negatives
                    (2 of 15 cases failed)""");
        }

        @Test
        void securityViolationOfAnotherThreadIsPassedOn() {
            assertThatThrownBy(() -> w.testGettersSetters(attribute("sandboxed", int.class), getter("getSandboxed", int.class)))
                    .isExactlyInstanceOf(SecurityException.class).hasMessage("forbidden by the sandbox");
        }

        @Test
        void securityViolationForAnInvalidValueIsNoRejection() {
            for (String name : List.of("guarded", "fenced")) {
                String setterName = "set" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
                assertThatThrownBy(() -> w.testGettersSetters(attribute(name, int.class), List.of(5, -1),
                        (Integer v) -> v >= 0, setter(setterName, int.class)))
                        .as(name).isExactlyInstanceOf(SecurityException.class).hasMessage("forbidden by the sandbox");
            }
        }

        @Test
        void stackOverflowOfALaterCaseIsShownInsteadOfTheFirstWrongValue() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            AssertionError e = org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class,
                    () -> w.testGettersSetters(attribute("deep", int.class), getter("getDeep", int.class)));
            assertThat(e).hasNoCause().hasMessage("""
                    Method:   getDeep()
                    Scenario: attribute -> getter, attribute deep
                    Input:    deep = 42
                    Expected: 42
                    Actual:   StackOverflowError: deep 42
                    (5 of 5 cases failed)
                    Hint: a StackOverflowError usually means endless recursion (a method keeps calling itself).""");
            assertThat(Failure.isResourceError(e)).isTrue();
        }

        @Test
        void setterMayStoreAnInvalidValueIfItThrows() { // "keep the value unchanged or throw an exception"
            assertThatCode(() -> w.testGettersSetters(attribute("positive", int.class), (Integer p) -> p >= 0,
                    getter("getPositive", int.class), setter("setPositive", int.class))).doesNotThrowAnyException();
        }

        @Test
        void throwingConditionMarksTheValueInvalid() {
            // the condition throws a NullPointerException for null; setLabel rejects null
            assertThatCode(() -> w.testGettersSetters(attribute("label", String.class), (String s) -> s.length() >= 0,
                    getter("getLabel", String.class), setter("setLabel", String.class))).doesNotThrowAnyException();
        }

        @Test
        void actualNameOfADeviatingGetterIsShown() {
            String message = failure(() -> w.testGettersSetters(attribute("size", int.class), getter("getSize", int.class)));
            assertThat(message)
                    .startsWith("Method:   getSizee()\nScenario: attribute -> getter, attribute size\nInput:    size = 7")
                    .contains("Expected: 7\nActual:   42")
                    .endsWith("(4 of 5 cases failed)");
        }

        @Test
        void getterOrSetterAloneCanBeTestedForReferenceTypes() {
            assertThatCode(() -> w.testGettersSetters(attribute("total", Integer.class), getter("getTotal", Integer.class)))
                    .doesNotThrowAnyException();
            assertThatCode(() -> w.testGettersSetters(attribute("total", Integer.class), setter("setTotal", Integer.class)))
                    .doesNotThrowAnyException();
        }

        @Test
        void getterOfAFinalAttributeIsChecked() {
            String message = failure(() -> w.testGettersSetters(attribute("limit", int.class), getter("getLimit", int.class)));
            assertThat(message).isEqualTo("""
                    Method:   getLimit()
                    Scenario: attribute -> getter, attribute limit
                    Input:    limit = 5
                    Expected: 5
                    Actual:   6""");
        }

        @Test
        void missingAttributeOrGetterIsReportedNotThrown() {
            // reference types, so the student's types are inspected for primitives
            String missingAttribute = failure(() -> w.testGettersSetters(attribute("ghostAttribute", Integer.class),
                    getter("getTotal", Integer.class), setter("setTotal", Integer.class)));
            assertThat(missingAttribute).contains("Attribute ghostAttribute in class BaseFixtures$GettersSetters is not implemented");

            String missingGetter = failure(() -> w.testGettersSetters(attribute("total", Integer.class),
                    getter("getGhostAttribute", Integer.class), setter("setTotal", Integer.class)));
            // nothing but the class exists
            assertThat(failure(() -> w.testGettersSetters(attribute("ghostAttribute", Integer.class),
                    getter("getGhostAttribute", Integer.class)))).contains("is not implemented as expected");
            // a sample that would not fit the setter does not hide that the setter is missing
            assertThat(failure(() -> w.testGettersSetters(attribute("total", Integer.class), List.of(2.5),
                    setter("setGhostAttribute", Integer.class))))
                    .contains("setGhostAttribute").contains("is not implemented as expected").doesNotContain("Input:");
            // a sample of a wrong class is a mistake in the test: no block for the student's getter
            assertThat(failure(() -> w.testGettersSetters(attribute("total", Integer.class), List.of("x"),
                    getter("getTotal", Integer.class)))).contains("total").contains("IllegalArgumentException").doesNotContain("Input:");
            // a missing getter is a structural failure: short form, no block
            assertThat(missingGetter)
                    .contains("getGhostAttribute")
                    .contains("is not implemented as expected")
                    .doesNotContain("Actual:");
        }

        @Test
        void sameObjectIsNotRequiredForNumbersAndCharacters() {
            LevenshteinSettings.setGettersSettersRequireSameObject(true);
            assertThatCode(() -> w.testGettersSetters(attribute("price", double.class),
                    getter("getPrice", double.class), setter("setPrice", double.class)))
                    .doesNotThrowAnyException();
            // characters above 127 are not cached, so every boxing creates a new object
            assertThatCode(() -> w.testGettersSetters(attribute("initial", char.class), List.of('é', 'ж', 'ß'),
                    getter("getInitial", char.class), setter("setInitial", char.class)))
                    .doesNotThrowAnyException();
        }
    }

    /** #56: arrays of the wrapper type; #53: more general types. */
    @Nested
    class DeviatingTypes {

        private final TestClassWrapper<Object> boxed = new TestClassWrapper<>("TypeFixtures$BoxedArrays", TestClassWrapper.PKG, "public", "static");
        private final AttributeWrapper<Object, boolean[]> flags = new AttributeWrapper<>(boxed, "flags", boolean[].class, "private");
        private final MethodWrapper<Object, boolean[]> getFlags = new MethodWrapper<>(boxed, "getFlags", boolean[].class, "public");
        private final MethodWrapper<Object, Void> setFlags =
                new MethodWrapper<>(boxed, "setFlags", void.class, new Class<?>[]{boolean[].class}, "public");
        private final List<boolean[]> samples = List.of(new boolean[]{true, false}, new boolean[]{false}, new boolean[0]);

        @Test
        void arraysOfTheWrapperTypePass() {
            assertThatCode(() -> boxed.testGettersSetters(flags, samples, getFlags, setFlags)).doesNotThrowAnyException();
            assertThatCode(() -> boxed.testGettersSetters(flags, samples, (boolean[] b) -> b.length >= 0, getFlags, setFlags))
                    .doesNotThrowAnyException(); // the condition gets a boolean[]
            LevenshteinSettings.setGettersSettersRequireSameObject(true);
            assertThatCode(() -> boxed.testGettersSetters(flags, samples, getFlags, setFlags)).doesNotThrowAnyException();
        }

        @Test
        void copyIsStillReportedIfTheSameObjectIsRequired() {
            MethodWrapper<Object, boolean[]> getCopy = new MethodWrapper<>(boxed, "getCopy", boolean[].class, "public");
            assertThatCode(() -> boxed.testGettersSetters(flags, samples, getCopy)).doesNotThrowAnyException();
            LevenshteinSettings.setGettersSettersRequireSameObject(true);
            assertThat(failure(() -> boxed.testGettersSetters(flags, samples, getCopy))).isEqualTo("""
                    Method:   getCopy()
                    Scenario: attribute -> getter, attribute flags
                    Input:    flags = [true, false]
                    Expected: [true, false]
                    Actual:   [true, false]
                    (3 of 3 cases failed)
                    Hint: Expected and Actual are different objects, but the very same object is required: the setter must store and the getter must return the object itself, not a copy or a new object.""");
        }

        /** Attribute Boolean[], getter and setter boolean[]: the values are copied on the way. */
        @Test
        void mixedArrayTypesAreComparedByContent() {
            TestClassWrapper<Object> mixed = new TestClassWrapper<>("TypeFixtures$MixedArrays", TestClassWrapper.PKG, "public", "static");
            AttributeWrapper<Object, boolean[]> attribute = new AttributeWrapper<>(mixed, "flags", boolean[].class, "private");
            MethodWrapper<Object, boolean[]> getter = new MethodWrapper<>(mixed, "getFlags", boolean[].class, "public");
            MethodWrapper<Object, Void> setter =
                    new MethodWrapper<>(mixed, "setFlags", void.class, new Class<?>[]{boolean[].class}, "public");
            assertThatCode(() -> mixed.testGettersSetters(attribute, samples, getter, setter)).doesNotThrowAnyException();
            LevenshteinSettings.setGettersSettersRequireSameObject(true);
            assertThat(failure(() -> mixed.testGettersSetters(attribute, samples, getter, setter)))
                    .contains("(9 of 9 cases failed)").contains("Hint: Expected and Actual are different objects");
        }

        /** #62: also for a more general type, the student gets a copy of the text and the original is compared. */
        @Test
        void textsInAMoreGeneralTypeAreComparedByText() {
            TestClassWrapper<Object> general = new TestClassWrapper<>("TypeFixtures$GeneralText", TestClassWrapper.PKG, "public", "static");
            AttributeWrapper<Object, StringBuilder> text = new AttributeWrapper<>(general, "text", StringBuilder.class, "private");
            MethodWrapper<Object, StringBuilder> getText = new MethodWrapper<>(general, "getText", StringBuilder.class, "public");
            Class<?>[] builder = {StringBuilder.class};
            MethodWrapper<Object, Void> setText = new MethodWrapper<>(general, "setText", void.class, builder, "public");
            MethodWrapper<Object, Void> setLoudText = new MethodWrapper<>(general, "setLoudText", void.class, builder, "public");
            List<StringBuilder> texts = List.of(new StringBuilder("la"), new StringBuilder());
            assertThatCode(() -> general.testGettersSetters(text, texts, getText, setText)).doesNotThrowAnyException();
            assertThat(failure(() -> general.testGettersSetters(text, texts, setLoudText)))
                    .contains("Expected: \"la\"").contains("Actual:   \"la!\"").endsWith("(2 of 2 cases failed)");
            assertThat(texts.get(0)).hasToString("la");
        }

        @Test
        void nullElementForAPrimitiveArrayFailsItsCase() {
            TestClassWrapper<Object> primitive = new TestClassWrapper<>("TypeFixtures$PrimitiveArrays", TestClassWrapper.PKG, "public", "static");
            AttributeWrapper<Object, Boolean[]> attribute = new AttributeWrapper<>(primitive, "flags", Boolean[].class, "private");
            MethodWrapper<Object, Boolean[]> getter = new MethodWrapper<>(primitive, "getFlags", Boolean[].class, "public");
            MethodWrapper<Object, Void> setter =
                    new MethodWrapper<>(primitive, "setFlags", void.class, new Class<?>[]{Boolean[].class}, "public");
            List<Boolean[]> withNull = List.of(new Boolean[]{true}, new Boolean[]{null});
            assertThat(failure(() -> primitive.testGettersSetters(attribute, withNull, setter)))
                    .contains("Actual:   Argument 1 ([null]) does not fit the parameter type boolean[] of public void setFlags(boolean[]).")
                    .endsWith("(1 of 2 cases failed)");
            assertThat(failure(() -> primitive.testGettersSetters(attribute, withNull, getter)))
                    .contains("Actual:   The value [null] does not fit the type boolean[] of attribute flags in TypeFixtures$PrimitiveArrays.")
                    .endsWith("(1 of 2 cases failed)");
        }

        @Test
        void moreGeneralTypesGetValuesOfTheExpectedType() {
            TestClassWrapper<Object> general = new TestClassWrapper<>("TypeFixtures$GeneralPrice", TestClassWrapper.PKG, "public", "static");
            AttributeWrapper<Object, Double> price = new AttributeWrapper<>(general, "price", double.class, "private");
            MethodWrapper<Object, Double> getPrice = new MethodWrapper<>(general, "getPrice", double.class, "public");
            MethodWrapper<Object, Void> setPrice =
                    new MethodWrapper<>(general, "setPrice", void.class, new Class<?>[]{double.class}, "public");
            assertThatCode(() -> general.testGettersSetters(price, getPrice, setPrice)).doesNotThrowAnyException();
            // a sample that does not fit the expected type fails its case only
            assertThat(failure(() -> general.testGettersSetters(new AttributeWrapper<>(general, "price", int.class, "private"),
                    List.of(3, 2.5), new MethodWrapper<>(general, "getPrice", int.class, "public"))))
                    .contains("Input:    price = 2.50\n").contains("does not fit the type int of attribute price")
                    .endsWith("(1 of 2 cases failed)");
            // own samples are shown as passed
            MethodWrapper<Object, Void> setNothing =
                    new MethodWrapper<>(general, "setNothing", void.class, new Class<?>[]{double.class}, "public");
            assertThat(failure(() -> general.testGettersSetters(price, List.of(3), setNothing))).contains("Input:    setNothing(3)\n");
            // the student casts to double: 3 must arrive as 3.0
            assertThatCode(() -> general.testGettersSetters(price, List.of(3, 4.5), getPrice, setPrice)).doesNotThrowAnyException();
        }
    }
}
