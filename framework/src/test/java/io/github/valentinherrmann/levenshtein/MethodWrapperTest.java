package io.github.valentinherrmann.levenshtein;

import static io.github.valentinherrmann.levenshtein.WrapperProperty.Existence.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import io.github.valentinherrmann.levenshtein.fixtures.TypeFixtures;
import io.github.valentinherrmann.levenshtein.fixtures.CallFixtures;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Lookup and invocation of methods by {@link MethodWrapper}.
 */
class MethodWrapperTest {

    static final String PKG = "io.github.valentinherrmann.levenshtein.fixtures";

    /** Minimal wrapper for a fixture class. */
    static class W<T> extends ClassWrapper<T> {
        W(String name, String... modifiers) {
            super(name, PKG, modifiers);
        }

        @Override
        public Object getObj(boolean forceNew) {
            return getObj(forceNew, null);
        }
    }

    private final W<Object> lookup = new W<>("CallFixtures$Lookup", "public", "static");
    private final W<Object> outcomes = new W<>("CallFixtures$Outcomes", "public", "static");

    @AfterEach
    void resetSettings() {
        LevenshteinSettings.reset();
    }

    private static String failure(Runnable call) {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        return org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class, call::run).getMessage();
    }

    private MethodWrapper<Object, Integer> lookupMethod(String name, Class<?>... params) {
        return new MethodWrapper<>(lookup, name, int.class, params, "public");
    }

    @Test
    void signatureKeyListsTheBinaryParameterNames() {
        assertThat(MethodWrapper.signatureKey("m", new Class<?>[0])).isEqualTo("m()");
        assertThat(MethodWrapper.signatureKey("m", new Class<?>[]{int.class})).isEqualTo("m(int)");
        assertThat(MethodWrapper.signatureKey("m", new Class<?>[]{int.class, String.class, int[].class}))
                .isEqualTo("m(int,java.lang.String,[I)");
    }

    @Test
    void closestNameWins() {
        MethodWrapper<Object, Integer> w = lookupMethod("computeTotalz");
        assertThat(w.getActualName()).isEqualTo("computeTotal");
        assertThat(w.getOverallExistence()).isEqualTo(DEVIATES);
    }

    @Test
    void closerParameterTypesWinForEqualDistance() {
        // identical parameter types are closer than boxed ones
        assertThat(lookupMethod("calculate", int.class).getActualName()).isEqualTo("calculateb");
        // boxed parameter types are closer than other numeric types
        assertThat(lookupMethod("measure", int.class).getActualName()).isEqualTo("measureb");
    }

    @Test
    void closerNameWithOtherParametersDoesNotHideAMatch() {
        MethodWrapper<Object, Double> cost = new MethodWrapper<>(lookup, "calculateCost", double.class, "public");
        assertThat(cost.getActualName()).isEqualTo("calculateCots");
        assertThat(cost.getActualParamTypes()).isEmpty();
        assertThat(cost.getOverallExistence()).isEqualTo(DEVIATES);
    }

    @Test
    void namesBeyondTheThresholdAreNotMatched() {
        MethodWrapper<Object, Integer> w = lookupMethod("xyz");
        assertThat(w.getOverallExistence()).isEqualTo(MISSING);
        assertThat(w.getActualName()).isNull();
        assertThat(w.actualToString()).isEqualTo("<missing>");
    }

    @Test
    void methodWithAnotherTypeIsReportedAsDeviation() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        W<Object> typos = new W<>("Fixtures$Typos", "public", "static"); // has int add(Integer, Integer)
        MethodWrapper<Object, Integer> add =
                new MethodWrapper<>(typos, "add", int.class, new Class<?>[]{String.class, String.class}, "public");
        assertThat(add.getOverallExistence()).isEqualTo(MISSING); // not usable in behaviour tests
        assertThat(add.getActualName()).isNull();
        assertThat(add.toString())
                .contains("DEVIATION in Fixtures$Typos")
                .contains("public int add(String, String)")
                .contains("public int add(Integer, Integer)")
                .contains("type does not match");
        MethodWrapper<Object, String> speed = new MethodWrapper<>(typos, "getMinSpeed", String.class, "public");
        assertThat(speed.getOverallExistence()).isEqualTo(MISSING);
        assertThat(speed.toString()).contains("public int getMinSpeed()").contains("type does not match");
        assertThat(new MethodWrapper<>(typos, "xyz", int.class, "public").toString()).contains("MISSING in");
    }

    @Test
    void incompatibleParametersAreNotMatched() {
        W<Object> typos = new W<>("Fixtures$Typos", "public", "static"); // has int add(Integer, Integer)
        assertThat(new MethodWrapper<>(typos, "add", int.class, new Class<?>[]{String.class, String.class}, "public")
                .getOverallExistence()).isEqualTo(MISSING);
        assertThat(new MethodWrapper<>(typos, "add", int.class, new Class<?>[]{Integer.class}, "public")
                .getOverallExistence()).isEqualTo(MISSING);
        assertThat(new MethodWrapper<>(typos, "add", int.class,
                new Class<?>[]{Integer.class, Integer.class, Integer.class}, "public").getOverallExistence()).isEqualTo(MISSING);
    }

    @Test
    void exactNameWithDeviatingParametersKeepsTheNameExact() {
        W<Object> typos = new W<>("Fixtures$Typos", "public", "static");
        MethodWrapper<Object, Integer> add =
                new MethodWrapper<>(typos, "add", int.class, new Class<?>[]{int.class, int.class}, "public");
        assertThat(add.getOverallExistence()).isEqualTo(DEVIATES);
        assertThat(add.name.existence).isEqualTo(EXACT);
        assertThat(add.getActualParamTypes()).containsExactly(Integer.class, Integer.class);

        MethodWrapper<Object, Integer> total = new MethodWrapper<>(typos, "totl", int.class, "public");
        assertThat(total.getActualName()).isEqualTo("total");
        assertThat(total.name.existence).isEqualTo(DEVIATES);
    }

    @Test
    void bridgeMethodsAreNoCandidates() {
        W<Object> ranked = new W<>("CallFixtures$Ranked", "public", "static");
        // only the synthetic bridge compareTo(Object) has these parameters
        MethodWrapper<Object, Integer> w =
                new MethodWrapper<>(ranked, "compareTO", int.class, new Class<?>[]{Object.class}, "public");
        assertThat(w.getOverallExistence()).isEqualTo(MISSING);
    }

    @Test
    void unexpectedStaticDeviates() {
        MethodWrapper<Object, Integer> answer = new MethodWrapper<>(outcomes, "answer", int.class, "public");
        assertThat(answer.getOverallExistence()).isEqualTo(DEVIATES);
        assertThat(new MethodWrapper<>(outcomes, "answer", int.class, "public", "static").getOverallExistence())
                .isEqualTo(EXACT);
    }

    @Test
    void methodOfMissingClassIsMissing() {
        W<Object> ghost = new W<>("CallFixtures$Ghost", "public", "static");
        MethodWrapper<Object, Integer> w = new MethodWrapper<>(ghost, "value", int.class, "public");
        assertThat(w.getOverallExistence()).isEqualTo(MISSING);
        assertThat(w.actualMethod()).isNull();
        assertThat(w.actualReturnType()).isNull();
        assertThat(w.getActualParamTypes()).isEmpty();
    }

    @Test
    void actualAccessorsRunTheLookup() {
        assertThat(lookupMethod("computeTotalz").actualMethod().getName()).isEqualTo("computeTotal");
        assertThat(new MethodWrapper<>(outcomes, "big", int.class, "public").actualReturnType()).isEqualTo(long.class);
        assertThat(lookupMethod("measure", int.class).getActualParamTypes()).containsExactly(Integer.class);
        // missing: the expected parameter types
        assertThat(lookupMethod("xyz", int.class).getActualParamTypes()).containsExactly(int.class);
    }

    @Test
    void expectedToStringWithoutReturnType() {
        MethodWrapper<Object, Object> w = new MethodWrapper<>(lookup, "computeTotal", (Class<Object>) null, new Class<?>[]{int.class}, "public");
        assertThat(w.expectedToString()).isEqualTo("public <missing> computeTotal(int)");
        assertThat(lookupMethod("computeTotal").expectedToString()).isEqualTo("public int computeTotal()");
    }

    @Test
    void staticMethodNeedsNoObject() { // the constructor of Outcomes throws
        MethodWrapper<Object, Integer> answer = new MethodWrapper<>(outcomes, "answer", int.class, "public", "static");
        assertThat(answer.invoke()).isEqualTo(42);
    }

    @Test
    void resultIsConvertedToTheExpectedType() {
        MethodWrapper<Object, Integer> big = new MethodWrapper<>(outcomes, "big", int.class, "public"); // student: long
        Object obj = outcomes.newObjWithoutConstructor();
        Object result = big.invokeOnSpecificObject(obj);
        assertThat(result).isInstanceOf(Integer.class).isEqualTo(5);
        assertThat((Object) big.invokeOnSpecificObjectWithContext(() -> "unused", obj)).isInstanceOf(Integer.class);
    }

    @Test
    void contextVariantsReturnTheResult() {
        Object obj = outcomes.newObjWithoutConstructor();
        MethodWrapper<Object, Integer> pair =
                new MethodWrapper<>(outcomes, "pair", int.class, new Class<?>[]{int.class, int.class}, "public");
        assertThat(pair.invokeOnSpecificObjectWithContext(() -> "unused", obj, 2, 3)).isEqualTo(5);
        assertThat(pair.invokeOnSpecificObject(obj, 2, 3)).isEqualTo(5);
    }

    @Test
    void criticalThrowablesOfStudentCodeArePassedOn() {
        Object obj = outcomes.newObjWithoutConstructor();
        MethodWrapper<Object, Void> forbidden = new MethodWrapper<>(outcomes, "forbidden", void.class, "public");
        MethodWrapper<Object, Void> failAssertion = new MethodWrapper<>(outcomes, "failAssertion", void.class, "public");

        assertThatThrownBy(() -> forbidden.invokeOnSpecificObject(obj))
                .isExactlyInstanceOf(SecurityException.class).hasMessage("forbidden by the sandbox");
        assertThatThrownBy(() -> failAssertion.invokeOnSpecificObject(obj))
                .isExactlyInstanceOf(AssertionError.class).hasMessage("checked by Ares");

        // also when another exception is expected
        assertThatThrownBy(() -> forbidden.invokeExpectingException(IllegalStateException.class, obj))
                .isExactlyInstanceOf(SecurityException.class);
        // unless it is the expected one
        assertThat(forbidden.invokeExpectingException(SecurityException.class, obj)).hasMessage("forbidden by the sandbox");
    }

    @Test
    void outOfMemoryOfStudentCodeIsReportedWithAHint() {
        Object obj = outcomes.newObjWithoutConstructor();
        MethodWrapper<Object, Void> outOfMemory = new MethodWrapper<>(outcomes, "outOfMemory", void.class, "public");
        assertThat(failure(() -> outOfMemory.invokeOnSpecificObjectWithContext(() -> "standard cases", obj)))
                .isEqualTo("""
                        Method:   outOfMemory()
                        Scenario: standard cases
                        Actual:   OutOfMemoryError: too much
                        Hint: an OutOfMemoryError usually means that a loop keeps making a String or a list bigger and never ends.""");
        assertThat(failure(() -> outOfMemory.invokeExpectingException(IllegalStateException.class, obj)))
                .isEqualTo("""
                        Method:   outOfMemory()
                        Expected: IllegalStateException is thrown
                        Actual:   OutOfMemoryError: too much
                        Hint: an OutOfMemoryError usually means that a loop keeps making a String or a list bigger and never ends.""");
        // the expected error is returned
        assertThat(outOfMemory.invokeExpectingException(OutOfMemoryError.class, obj)).hasMessage("too much");
        // the block can be told apart from other failures without reading its message
        AssertionError block = org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class,
                () -> outOfMemory.invokeOnSpecificObject(obj));
        assertThat(block).isExactlyInstanceOf(AssertionError.class).hasNoCause();
        assertThat(Failure.isResourceError(block)).isTrue();
    }

    @Test
    void otherErrorsOfTheVirtualMachineAreReportedWithoutAHint() {
        Object obj = outcomes.newObjWithoutConstructor();
        MethodWrapper<Object, Void> internalError = new MethodWrapper<>(outcomes, "internalError", void.class, "public");
        assertThat(failure(() -> internalError.invokeOnSpecificObject(obj))).isEqualTo("""
                Method:   internalError()
                Actual:   InternalError: broken VM""");
        AssertionError block = org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class,
                () -> internalError.invokeOnSpecificObject(obj));
        assertThat(Failure.isResourceError(block)).isFalse();
    }

    @Test
    void otherExceptionThanExpectedFails() {
        Object obj = outcomes.newObjWithoutConstructor();
        MethodWrapper<Object, Void> boom = new MethodWrapper<>(outcomes, "boom", void.class, "public");
        assertThat(failure(() -> boom.invokeExpectingException(ArithmeticException.class, obj)))
                .contains("ArithmeticException")
                .contains("IllegalStateException: boom");
        assertThat(boom.invokeExpectingException(RuntimeException.class, obj)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void nullAsArgumentArray() {
        Object obj = outcomes.newObjWithoutConstructor();
        MethodWrapper<Object, Integer> none = new MethodWrapper<>(outcomes, "none", int.class, "public");
        MethodWrapper<Object, Integer> count =
                new MethodWrapper<>(outcomes, "countOrMinusOne", int.class, new Class<?>[]{int[].class}, "public");
        MethodWrapper<Object, Integer> pair =
                new MethodWrapper<>(outcomes, "pair", int.class, new Class<?>[]{int.class, int.class}, "public");
        assertThat(none.invokeOnSpecificObject(obj, (Object[]) null)).isEqualTo(7);
        assertThat(count.invokeOnSpecificObject(obj, (Object[]) null)).isEqualTo(-1);
        assertThat(count.invokeOnSpecificObject(obj, (Object) null)).isEqualTo(-1);
        assertThatThrownBy(() -> pair.invokeOnSpecificObject(obj, (Object[]) null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expects 2 argument(s), but 0 were passed");
    }

    @Test
    void characterArgumentIsConvertedToANumber() {
        W<Object> typos = new W<>("Fixtures$Typos", "public", "static"); // long scale(int factor)
        MethodWrapper<Object, Long> scale = new MethodWrapper<>(typos, "scale", long.class, new Class<?>[]{int.class}, "public");
        assertThat(scale.invokeOnSpecificObject(typos.newObjWithoutConstructor(), 'A')).isEqualTo(65L);
    }

    @Test
    void argumentsAreShownAsPassedAlsoForCollections() {
        Object obj = outcomes.newObjWithoutConstructor();
        MethodWrapper<Object, Void> clear =
                new MethodWrapper<>(outcomes, "clearAndFail", void.class, new Class<?>[]{java.util.Collection.class}, "public");
        List<Integer> values = new ArrayList<>(List.of(1, 2, 3));
        assertThat(failure(() -> clear.invokeOnSpecificObject(obj, values)))
                .contains("Input:    [1, 2, 3]")
                .endsWith("Actual:   IllegalStateException: cleared");
        assertThat(values).isEmpty();

        MethodWrapper<Object, Void> append =
                new MethodWrapper<>(outcomes, "appendAndFail", void.class, new Class<?>[]{StringBuilder.class}, "public");
        StringBuilder text = new StringBuilder("text");
        assertThat(failure(() -> append.invokeOnSpecificObject(obj, text)))
                .contains("Input:    \"text\"\n");
        assertThat(text).hasToString("text changed");
        text.setLength(4);
        assertThat(failure(() -> append.invokeExpectingException(ArithmeticException.class, obj, text)))
                .contains("Input:    \"text\"\n");

        CallFixtures.StudentCollection own = new CallFixtures.StudentCollection(new ArrayList<>(List.of(4, 5)));
        assertThat(failure(() -> clear.invokeOnSpecificObject(obj, own))).contains("Input:    []");
    }

    // #53: more general parameter types ---------------------------------------------------------------

    private final W<Object> overloads = new W<>("TypeFixtures$Overloads", "public", "static");

    private MethodWrapper<Object, String> taking(String name, Class<?>... params) {
        return new MethodWrapper<>(overloads, name, String.class, params, "public");
    }

    @Test
    void moreGeneralParameterDeviatesAndIsUsed() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        W<Object> defender = new W<>("TypeFixtures$Defender", "public", "static");
        TypeFixtures.Forward rival = new TypeFixtures.Forward();
        Object obj = new TypeFixtures.Defender(1.5, rival);
        MethodWrapper<Object, Boolean> marks =
                new MethodWrapper<>(defender, "marks", boolean.class, new Class<?>[]{TypeFixtures.Forward.class}, "public");
        assertThat(marks.getOverallExistence()).isEqualTo(DEVIATES);
        assertThat(marks.toString()).contains("marks(Forward)").contains("marks(Object)").doesNotContain("type does not match");
        assertThat(marks.invokeOnSpecificObject(obj, rival)).isTrue();
        assertThat(marks.invokeOnSpecificObject(obj, new TypeFixtures.Forward())).isFalse();

        // the student casts the Object to Double: an int of the test arrives as double, as for a double parameter
        MethodWrapper<Object, Double> raise =
                new MethodWrapper<>(defender, "raise", double.class, new Class<?>[]{double.class}, "public");
        assertThat(raise.invokeOnSpecificObject(obj, 2)).isEqualTo(3.5);
        assertThat(failure(() -> raise.invokeExpectingException(ClassCastException.class, obj, 2)))
                .endsWith("Actual:   no exception was thrown");

        MethodWrapper<Object, Double> price = new MethodWrapper<>(defender, "getPrice", double.class, "public");
        assertThat(price.getOverallExistence()).isEqualTo(DEVIATES); // Object for double as return type
        assertThat(price.invokeOnSpecificObject(obj)).isEqualTo(1.5);
    }

    @Test
    void moreGeneralParameterIsOnlyUsedWithoutACloserMethod() {
        // the typo with the right parameter was found before #53 and still is
        MethodWrapper<Object, String> transfer = taking("transfer", TypeFixtures.Forward.class);
        assertThat(transfer.getActualName()).isEqualTo("transfr");
        assertThat(taking("flags", boolean[].class).getActualName()).isEqualTo("flagz");
        assertThat(taking("select", TypeFixtures.Forward.class).getActualParamTypes()).containsExactly(TypeFixtures.Player.class);
        assertThat(taking("select", String.class).getActualParamTypes()).containsExactly(Object.class);
        assertThat(taking("narrow", TypeFixtures.Player.class).getOverallExistence()).isEqualTo(MISSING);
    }

    // #56: arrays of the wrapper type -----------------------------------------------------------------

    private final W<Object> boxed = new W<>("TypeFixtures$BoxedArrays", "public", "static");

    private <R> MethodWrapper<Object, R> boxed(String name, Class<R> type, Class<?>... params) {
        return new MethodWrapper<>(boxed, name, type, params, "public");
    }

    @Test
    void arraysOfTheWrapperTypeAreConverted() {
        MethodWrapper<Object, Integer> total = boxed("total", int.class, int[].class); // student: int...
        assertThat(total.getOverallExistence()).isEqualTo(EXACT);
        assertThat(total.invoke((Object) new int[]{1, 2})).isEqualTo(3);
        MethodWrapper<Object, Integer> sum = boxed("sum", int.class, int[].class); // student: Integer...
        assertThat(sum.getOverallExistence()).isEqualTo(DEVIATES);
        assertThat(sum.invoke((Object) new int[]{1, 2, 3})).isEqualTo(6);

        Object obj = new TypeFixtures.BoxedArrays(new Boolean[]{true, false});
        MethodWrapper<Object, boolean[]> flags = boxed("getFlags", boolean[].class);
        assertThat(flags.getOverallExistence()).isEqualTo(DEVIATES);
        assertThat(flags.invokeOnSpecificObject(obj)).containsExactly(true, false);
        assertThat(flags.invokeOnSpecificObject(new TypeFixtures.BoxedArrays())).isNull();
        assertThat(failure(() -> flags.invokeOnSpecificObject(new TypeFixtures.BoxedArrays(new Boolean[1]))))
                .isEqualTo("The value [null] of type Boolean[] cannot be converted to the expected type boolean[].");

        MethodWrapper<Object, boolean[][]> invert = boxed("invert", boolean[][].class, boolean[][].class);
        boolean[][] grid = {{true}, {false, true}};
        assertThat(invert.invoke((Object) grid)).isDeepEqualTo(new boolean[][]{{false}, {true, false}});
        assertThat(grid).isDeepEqualTo(new boolean[][]{{false}, {true, false}});
    }

    @Test
    void changesOfAConvertedArrayReachTheTest() {
        int[] values = {1, 2, 3};
        boxed("reverse", void.class, int[].class).invoke((Object) values);
        assertThat(values).containsExactly(3, 2, 1);
        assertThat(boxed("reversedFirst", int.class, int[].class).invoke((Object) values)).isEqualTo(1);

        // also if the call throws: a test that the array stays unchanged must fail
        assertThat(failure(() -> boxed("zeroAndFail", void.class, int[].class).invoke((Object) values)))
                .contains("Input:    [1, 2, 3]").endsWith("Actual:   IllegalStateException: zeroed");
        assertThat(values).containsExactly(0, 0, 0);
        int[] more = {4};
        assertThat(boxed("zeroAndFail", void.class, int[].class)
                .invokeExpectingException(IllegalStateException.class, null, (Object) more)).hasMessage("zeroed");
        assertThat(more).containsExactly(0);
    }

    @Test
    void sameArrayForTwoParametersStaysTheSame() {
        int[] values = {1, 2};
        assertThat(boxed("fillFirst", boolean.class, int[].class, int[].class).invoke(values, values)).isTrue();
        assertThat(values).containsExactly(9, 2);
        int[] other = {1, 2};
        assertThat(boxed("fillFirst", boolean.class, int[].class, int[].class).invoke(values, other)).isFalse();
        assertThat(other).containsExactly(1, 2);
        boxed("raiseLast", void.class, int[].class, int[].class, int[].class).invoke(values, other, other);
        assertThat(values).containsExactly(9, 2);
        assertThat(other).containsExactly(3, 2);
    }

    @Test
    void sameArrayForParametersOfDifferentTypesKeepsAllChanges() {
        int[] values = {1, 2, 3};
        boxed("fillBoth", void.class, int[].class, int[].class).invoke(values, values); // (Integer[], int[])
        assertThat(values).containsExactly(8, 9, 3);
    }

    @Test
    void unchangedInnerArraysAreKept() {
        boolean[] empty = {};
        boolean[][] grid = {{true}, empty};
        boxed("invert", boolean[][].class, boolean[][].class).invoke((Object) grid);
        assertThat(grid[0]).containsExactly(false);
        assertThat(grid[1]).isSameAs(empty);
    }

    @Test
    void changesInDeeplyNestedArraysReachTheTest() {
        int[][][][] values = {{{{1, 2}}}};
        boxed("zeroDeep", void.class, int[][][][].class).invoke((Object) values);
        assertThat(values[0][0][0]).containsExactly(0, 2);
    }

    /** Copying the array for each call would take several seconds. */
    @Test
    void callsWithALargeArrayOfTheRightTypeStayFast() {
        int[] values = new int[4_000_000];
        MethodWrapper<Object, Integer> length = boxed("length", int.class, int[].class);
        assertTimeout(Duration.ofSeconds(2), () -> {
            for (int i = 0; i < 3000; i++) {
                length.invoke((Object) values);
            }
        });
    }

    /** The wrapper of a class with both methods, of which the student only wrote getMinSpeed(Integer[]). */
    static class SpeedsWrapper extends W<Object> {
        final MethodWrapper<Object, Integer> min;
        final MethodWrapper<Object, Integer> max = new MethodWrapper<>(this, "getMaxSpeed", int.class, new Class<?>[]{int[].class}, "public");

        /** For a closer type than an array, only the exact signature belongs to the other wrapper. */
        final MethodWrapper<Object, Integer> minOfInt = new MethodWrapper<>(this, "getMinSpeed", int.class, new Class<?>[]{int.class}, "public");
        final MethodWrapper<Object, Integer> maxOfInt = new MethodWrapper<>(this, "getMaxSpeed", int.class, new Class<?>[]{int.class}, "public");

        SpeedsWrapper(Class<?> minParameter) {
            super("TypeFixtures$Speeds", "public", "static");
            min = new MethodWrapper<>(this, "getMinSpeed", int.class, new Class<?>[]{minParameter}, "public");
        }
    }

    @Test
    void methodOfAnotherWrapperIsNotTakenForAConvertedArray() {
        SpeedsWrapper speeds = new SpeedsWrapper(int[].class);
        assertThat(speeds.min.getOverallExistence()).isEqualTo(DEVIATES);
        assertThat(speeds.max.getOverallExistence()).isEqualTo(MISSING);
        assertThat(speeds.minOfInt.getActualName()).isEqualTo("getMinSpeed");
        assertThat(speeds.maxOfInt.getActualName()).isEqualTo("getMinSpeed");
        // the other wrapper cannot use the method: it is still found by its similar name
        assertThat(new SpeedsWrapper(String.class).max.getActualName()).isEqualTo("getMinSpeed");
    }

    @Test
    void nullInAConvertedArrayIsNoExceptionOfTheStudent() {
        MethodWrapper<Object, Void> clear = boxed("clear", void.class, int[].class);
        for (Class<? extends Throwable> expected : List.of(IllegalStateException.class, AssertionError.class)) {
            assertThat(failure(() -> clear.invokeExpectingException(expected, null, (Object) new int[]{1, 2}))).isEqualTo("""
                    Method:   clear(Integer[])
                    Input:    [1, 2]
                    Expected: %s is thrown
                    Actual:   no exception was thrown""".formatted(expected.getSimpleName()));
        }
    }

    @Test
    void nullInAConvertedArrayAfterTheCallFailsReadably() {
        int[] values = {1, 2};
        assertThat(failure(() -> boxed("clear", void.class, int[].class).invoke((Object) values))).isEqualTo("""
                Method:   clear(Integer[])
                Input:    [1, 2]
                Actual:   The value [null, null] of type Integer[] cannot be converted to the expected type int[].""");
        // an exception of the student code is reported instead
        assertThat(failure(() -> boxed("clearAndFail", void.class, int[].class).invoke((Object) values)))
                .endsWith("Actual:   IllegalStateException: cleared");
        assertThat(values).containsExactly(1, 2);
    }

    private W<Object> feedback(String name) {
        return new W<>("FeedbackFixtures$" + name, "public", "static");
    }

    private <R> MethodWrapper<Object, R> expect(W<Object> parent, String name, Class<R> type, Class<?>... params) {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        return new MethodWrapper<>(parent, name, type, params, "public");
    }

    private static String closest(String shown, int percent) {
        return "Closest:\t" + shown + " (" + percent + " % of the name differs, up to 20 % counts as a typo)\n";
    }

    /** A missing getter beside its setter. */
    static class Open extends W<Object> {
        final MethodWrapper<Object, Boolean> isOpen = new MethodWrapper<>(this, "isOpen", boolean.class, "public");
        final MethodWrapper<Object, Void> setOpen =
                new MethodWrapper<>(this, "setOpen", void.class, new Class<?>[]{boolean.class}, "public");

        Open() {
            super("FeedbackFixtures$Stock", "public", "static");
        }
    }

    @Test
    void closestMethodIsShown() {
        W<Object> stock = feedback("Stock");
        assertThat(expect(stock, "getPrice", double.class)).hasToString("""
                ❌ MISSING in FeedbackFixtures$Stock ❌
                Other tests that need this element fail as well.
                Expect:\tpublic double getPrice()
                """ + closest("isPrice()", 38));
        assertThat(expect(stock, "loading", int.class).toString()).endsWith(closest("loadA()", 43));

        assertThat(new Open().isOpen.toString()).endsWith(closest("getOpen()", 43));
    }

    @Test
    void closestMethodNeedsTheTypes() {
        W<Object> stock = feedback("Stock");
        assertThat(expect(stock, "getPrice", String.class).toString()).contains("MISSING").doesNotContain("Closest");
        assertThat(expect(stock, "takePrice", double.class, String.class).toString())
                .contains("MISSING").doesNotContain("Closest");
    }

    @Test
    void missingClassOrReturnTypeHasNoClosestName() {
        assertThat(expect(feedback("DoesNotExistAtAll"), "getPrice", double.class).toString())
                .contains("MISSING").doesNotContain("Closest");
        MethodWrapper<Object, Object> typed =
                new MethodWrapper<>(feedback("Stock"), "loading", feedback("DoesNotExistAtAll"), "public");
        assertThat(typed.toString()).doesNotContain("Closest").doesNotContain("Am ähnlichsten");
    }

    /** Two expected getters for the only one of the student: {@code getMinSpeeds} finds {@code getMinSpeed}. */
    static class Speeds extends W<Object> {
        final MethodWrapper<Object, Integer> speed = new MethodWrapper<>(this, "getSpeed", int.class, "public");
        final MethodWrapper<Object, Integer> minSpeeds = new MethodWrapper<>(this, "getMinSpeeds", int.class, "public");

        Speeds() {
            super("FeedbackFixtures$Single", "public", "static");
        }
    }

    /** Two expected setters with similar names: {@code setLimit(int)} finds the student's {@code setLimit(long)}. */
    static class Limits extends W<Object> {
        final MethodWrapper<Object, Void> limits =
                new MethodWrapper<>(this, "setLimits", void.class, new Class<?>[]{String.class}, "public");
        final MethodWrapper<Object, Void> limit =
                new MethodWrapper<>(this, "setLimit", void.class, new Class<?>[]{int.class}, "public");

        Limits() {
            super("FeedbackFixtures$Single", "public", "static");
        }
    }

    /** Two expected methods with unrelated names and the same parameters. */
    static class Unrelated extends W<Object> {
        final MethodWrapper<Object, Double> price = new MethodWrapper<>(this, "getPrice", double.class, "public");
        final MethodWrapper<Object, Double> other = new MethodWrapper<>(this, "weight", double.class, "public");

        Unrelated() {
            super("FeedbackFixtures$Stock", "public", "static");
        }
    }

    @Test
    void otherMethodWrappersOnlyHideNamesTheyAccept() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        assertThat(new Unrelated().price.toString()).endsWith(closest("isPrice()", 38));
    }

    @Test
    void closestMethodHasTheSmallestDistanceWithinTheLimit() {
        W<Object> stock = feedback("Stock");
        assertThat(expect(stock, "loadingB", int.class).toString()).endsWith(closest("loadB()", 38));
        assertThat(expect(stock, "somethingElse", int.class).toString())
                .contains("MISSING").doesNotContain("Closest");
    }

    @Test
    void syntheticMethodsAreNoCandidates() {
        // javac names the lambda in loadA "lambda$loadA$0"
        assertThat(expect(feedback("Stock"), "lambda$loadA$1", void.class).actualMethod()).isNull();
    }

    /** Two setters with similar names: the student's {@code setLimit(String)} also fits {@code setLimits}. */
    static class SimilarSetters extends W<Object> {
        final MethodWrapper<Object, Void> limit =
                new MethodWrapper<>(this, "setLimit", void.class, new Class<?>[]{int.class}, "public");
        final MethodWrapper<Object, Void> limits =
                new MethodWrapper<>(this, "setLimits", void.class, new Class<?>[]{String.class}, "public");

        SimilarSetters() {
            super("FeedbackFixtures$Texts", "public", "static");
        }
    }

    /** Two overloads; the student's {@code setLimit(long)} only fits the first. */
    static class Overloads extends W<Object> {
        final MethodWrapper<Object, Void> number =
                new MethodWrapper<>(this, "setLimit", void.class, new Class<?>[]{int.class}, "public");
        final MethodWrapper<Object, Void> text =
                new MethodWrapper<>(this, "setLimit", void.class, new Class<?>[]{String.class}, "public");

        Overloads() {
            super("FeedbackFixtures$Single", "public", "static");
        }
    }

    @Test
    void exactNameWithAnotherTypeIsShownAlthoughATypoWouldFitAnotherWrapper() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        assertThat(new SimilarSetters().limit.toString()).startsWith("⚠️ DEVIATION").contains("setLimit(String)");
    }

    /** Two overloads that both do not fit the student's {@code setLimit(long)}. */
    static class OtherOverloads extends W<Object> {
        final MethodWrapper<Object, Void> flag =
                new MethodWrapper<>(this, "setLimit", void.class, new Class<?>[]{boolean.class}, "public");
        final MethodWrapper<Object, Void> text =
                new MethodWrapper<>(this, "setLimit", void.class, new Class<?>[]{String.class}, "public");

        OtherOverloads() {
            super("FeedbackFixtures$Single", "public", "static");
        }
    }

    @Test
    void otherTypeIsShownIfNoOverloadFits() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        assertThat(new OtherOverloads().text.toString()).startsWith("⚠️ DEVIATION").contains("setLimit(long)");
    }

    /** {@code setItem} is expected with another parameter than the student's. */
    static class Items extends W<Object> {
        final MethodWrapper<Object, Void> add =
                new MethodWrapper<>(this, "addItem", void.class, new Class<?>[]{String.class}, "public");
        final MethodWrapper<Object, Void> set =
                new MethodWrapper<>(this, "setItem", void.class, new Class<?>[]{boolean.class}, "public");

        Items() {
            super("FeedbackFixtures$Items", "public", "static");
        }
    }

    static class MinMax extends W<Object> {
        final MethodWrapper<Object, Void> min =
                new MethodWrapper<>(this, "setMinSpeed", void.class, new Class<?>[]{int.class}, "public");
        final MethodWrapper<Object, Void> max =
                new MethodWrapper<>(this, "setMaxSpeed", void.class, new Class<?>[]{int.class}, "public");

        MinMax() {
            super("FeedbackFixtures$MaxOnly", "public", "static");
        }
    }

    @Test
    void typoNameWithAnotherTypeIsShownIfNoOtherWrapperClaimsIt() {
        assertThat(expect(feedback("TypoSetter"), "setPrice", void.class, double.class).toString())
                .startsWith("⚠️ DEVIATION").contains("setPrise(String)");
    }

    @Test
    void methodNamedByAnotherWrapperIsNotTheClosestName() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        assertThat(new Items().add.toString()).startsWith("❌ MISSING").doesNotContain("setItem");
    }

    @Test
    void methodNamedByAnotherWrapperIsNotShownAsAnotherType() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        MinMax both = new MinMax();
        assertThat(both.min.toString()).startsWith("❌ MISSING").doesNotContain("setMaxSpeed(");
        assertThat(both.max.toString()).startsWith("⚠️ DEVIATION").contains("setMaxSpeed(String)");
    }

    @Test
    void methodOfAnOverloadIsNotShownAsAnotherType() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        assertThat(new Overloads().text.toString()).startsWith("❌ MISSING").doesNotContain("setLimit(long)");
    }

    @Test
    void methodOfAnotherWrapperIsNotShown() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        assertThat(new Speeds().speed.toString()).contains("MISSING").doesNotContain("Closest");
        assertThat(expect(feedback("Single"), "getSpeed", int.class).toString())
                .endsWith(closest("getMinSpeed()", 28));
    }

    @Test
    void closestMethodShowsItsParameters() {
        assertThat(expect(feedback("Stock"), "adjustPrice", void.class, double.class).toString())
                .endsWith(closest("setPrice(double)", 46));
    }

    @Test
    void methodWithAnotherParameterCountIsOnlyShownForTheExactName() {
        W<Object> stock = feedback("Stock");
        assertThat(expect(stock, "getPrice", double.class).toString())
                .startsWith("❌ MISSING").doesNotContain("setPrice");
        assertThat(expect(stock, "isPrice", double.class, int.class).toString())
                .startsWith("⚠️ DEVIATION").contains("Actual:\tpublic double isPrice()\n");
    }

    @Test
    void otherTypeOfAnotherWrapperIsNotShown() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        Limits both = new Limits();
        assertThat(both.limit.actualMethod()).isNotNull();
        assertThat(both.limits.toString()).startsWith("❌ MISSING").doesNotContain("setLimit(long)");
    }
}
