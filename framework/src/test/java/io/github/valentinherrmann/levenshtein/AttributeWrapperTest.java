package io.github.valentinherrmann.levenshtein;

import static io.github.valentinherrmann.levenshtein.WrapperProperty.Existence.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.valentinherrmann.levenshtein.fixtures.TypeFixtures;
import io.github.valentinherrmann.levenshtein.fixtures.BaseFixtures;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link AttributeWrapper} and the modifier grading of {@link Wrapper}.
 */
class AttributeWrapperTest {

    private final TestClassWrapper<Object> modifiers = TestClassWrapper.base("Modifiers", "public", "static");

    private <V> AttributeWrapper<Object, V> attribute(ClassWrapper<Object> parent, String name, Class<V> type, String... mods) {
        return new AttributeWrapper<>(parent, name, type, mods);
    }

    @AfterEach
    void resetSettings() {
        LevenshteinSettings.reset();
    }

    @Nested
    class Modifiers { // docs/matching.md, section "Modifiers"

        private WrapperProperty.Existence grade(String name, String... mods) {
            return attribute(modifiers, name, int.class, mods).getOverallExistence();
        }

        @Test
        void noExpectedModifierMeansPackagePrivate() {
            assertThat(grade("packagePrivate")).isEqualTo(EXACT);
            assertThat(grade("publicField")).isEqualTo(DEVIATES);
            assertThat(grade("protectedField")).isEqualTo(DEVIATES);
            assertThat(grade("privateField")).isEqualTo(DEVIATES);
        }

        @Test
        void allExpectedModifiersPresentIsExact() {
            assertThat(grade("publicField", "public")).isEqualTo(EXACT);
            assertThat(grade("protectedField", "protected")).isEqualTo(EXACT);
            assertThat(grade("privateField", "private")).isEqualTo(EXACT);
            assertThat(grade("staticField", "public static")).isEqualTo(EXACT);
            assertThat(grade("finalField", "public", "final")).isEqualTo(EXACT);
        }

        @Test
        void missingModifiersDeviate() {
            // a missing static is a deviation since #35: the attribute is used on the default object
            assertThat(grade("publicField", "public static")).isEqualTo(DEVIATES);
            assertThat(grade("publicField", "public final")).isEqualTo(DEVIATES);
            assertThat(grade("privateField", "public")).isEqualTo(DEVIATES);
            assertThat(grade("publicField", "private")).isEqualTo(DEVIATES);
        }

        @Test
        void unexpectedStaticDeviatesForClassesOnly() {
            assertThat(grade("staticField", "public")).isEqualTo(DEVIATES);
            TestClassWrapper<Object> constants = TestClassWrapper.base("Constants", "public static abstract interface");
            assertThat(attribute(constants, "LIMIT", int.class, "public final").getOverallExistence()).isEqualTo(EXACT);
        }

        @Test
        void actualModifiersAreReported() {
            assertThat(attribute(modifiers, "publicField", int.class, "public").getActualModifiers()).isEqualTo("public");
            assertThat(attribute(modifiers, "staticField", int.class, "public").getActualModifiers()).isEqualTo("public static");
            assertThat(attribute(modifiers, "packagePrivate", int.class).getActualModifiers()).isEmpty();
            assertThat(attribute(modifiers, "ghostAttribute", int.class).getActualModifiers()).isNull();
        }

        @Test
        void parentOfAClassWrapperIsTheClassWrapperItself() {
            assertThat(modifiers.getParentClassWrapper()).isSameAs(modifiers);
            assertThat(attribute(modifiers, "publicField", int.class).getParentClassWrapper()).isSameAs(modifiers);
        }

        @Test
        void expectedInterfaceIsShownAsInterface() {
            TestClassWrapper<Object> constants = TestClassWrapper.base("Constants", "public static abstract interface");
            assertThat(constants.expectedToString()).isEqualTo("public static abstract interface BaseFixtures$Constants");
            assertThat(modifiers.expectedToString()).isEqualTo("public static class BaseFixtures$Modifiers");
        }
    }

    @Nested
    class Lookup {

        @Test
        void typeAndFinalnessAreAvailableWithoutPriorCheck() {
            assertThat(attribute(modifiers, "text", String.class, "private").actualFieldType()).isEqualTo(String.class);
            assertThat(attribute(modifiers, "texts", Object.class, "private").actualFieldType()).isEqualTo(String.class);
            assertThat(attribute(modifiers, "ghostAttribute", int.class).actualFieldType()).isNull();
            assertThat(attribute(modifiers, "finalField", int.class, "public final").isFinal()).isTrue();
            assertThat(attribute(modifiers, "publicField", int.class, "public").isFinal()).isFalse();
            assertThat(attribute(modifiers, "ghostAttribute", int.class).isFinal()).isFalse();
        }

        @Test
        void tooDifferentNameIsMissing() {
            AttributeWrapper<Object, Integer> ghost = attribute(modifiers, "ghostAttribute", int.class, "private");
            assertThat(ghost.getOverallExistence()).isEqualTo(MISSING);
            assertThat(ghost.getActualName()).isNull();
            assertThat(ghost.actualToString()).isEqualTo("<missing>");
        }

        @Test
        void attributeOfAMissingClassIsMissing() {
            TestClassWrapper<Object> missing = TestClassWrapper.base("DoesNotExistAtAll", "public");
            AttributeWrapper<Object, Integer> a = attribute(missing, "value", int.class, "private");
            assertThat(a.getOverallExistence()).isEqualTo(MISSING);
            assertThat(a.actualFieldType()).isNull();
            assertThatCode(a::toString).doesNotThrowAnyException();
        }

        @Test
        void deviatingNameIsFoundAndShown() {
            AttributeWrapper<Object, Integer> a = attribute(modifiers, "privatField", int.class, "private");
            assertThat(a.getOverallExistence()).isEqualTo(DEVIATES);
            assertThat(a.getActualName()).isEqualTo("privateField");
            assertThat(a.expectedToString()).isEqualTo("private int privatField");
            assertThat(a.actualToString()).isEqualTo("private int privateField");
        }

        @Test
        void signaturesAreShownWithoutSurplusSpaces() { // also without a prior lookup
            assertThat(attribute(modifiers, "packagePrivate", int.class).expectedToString()).isEqualTo("int packagePrivate");
            assertThat(attribute(modifiers, "packagePrivate", int.class).actualToString()).isEqualTo("int packagePrivate");
            assertThat(attribute(modifiers, "texts", null, "private").expectedToString()).isEqualTo("private <missing> texts");
        }

        @Test
        void deviatingTypeIsShown() {
            // the student's type is a supertype of the expected one
            AttributeWrapper<Object, String> a = attribute(modifiers, "box", String.class, "private");
            assertThat(a.getOverallExistence()).isEqualTo(DEVIATES);
            assertThat(a.actualToString()).isEqualTo("private Object box");
            // a subtype is no deviation
            assertThat(attribute(modifiers, "text", Object.class, "private").getOverallExistence()).isEqualTo(MISSING);
        }

        @Test
        void attributeWithAnotherTypeIsReportedAsDeviation() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            AttributeWrapper<Object, Integer> text = attribute(modifiers, "text", int.class, "private");
            assertThat(text.getOverallExistence()).isEqualTo(MISSING); // not usable in behaviour tests
            assertThat(text.toString())
                    .contains("DEVIATION in BaseFixtures$Modifiers")
                    .contains("private int text")
                    .contains("private String text")
                    .contains("type does not match")
                    .doesNotContain("MISSING");
        }

        @Test
        void wrapperToStringDependsOnTheState() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            assertThat(attribute(modifiers, "publicField", int.class, "public")).hasToString("public int publicField");
            assertThat(attribute(modifiers, "publicFeld", int.class, "public").toString())
                    .contains("DEVIATION in BaseFixtures$Modifiers")
                    .contains("public int publicFeld")
                    .contains("public int publicField");
            assertThat(attribute(modifiers, "ghostAttribute", int.class, "public").toString())
                    .contains("MISSING in BaseFixtures$Modifiers")
                    .contains("public int ghostAttribute");
        }

        @Test
        void reportsSayWhatTheVerdictMeans() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            assertThat(attribute(modifiers, "publicFeld", int.class, "public")).hasToString("""
                    ⚠️ DEVIATION in BaseFixtures$Modifiers ⚠️
                    The structural test fails because of this. Other tests that need this element use the actual element.
                    Expect:\tpublic int publicFeld
                    Actual:\tpublic int publicField
                    """);
            assertThat(attribute(modifiers, "text", int.class, "private")).hasToString("""
                    ⚠️ DEVIATION in BaseFixtures$Modifiers ⚠️
                    The structural test fails because of this.
                    Expect:\tprivate int text
                    Actual:\tprivate String text
                    type does not match: tests that need the expected type fail
                    """);
            assertThat(attribute(modifiers, "ghostAttribute", int.class, "public")).hasToString("""
                    ❌ MISSING in BaseFixtures$Modifiers ❌
                    Other tests that need this element fail as well.
                    Expect:\tpublic int ghostAttribute
                    """);

            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.DEUTSCH);
            assertThat(attribute(modifiers, "publicFeld", int.class, "public")).hasToString("""
                    ⚠️ ABWEICHUNG in BaseFixtures$Modifiers ⚠️
                    Deshalb schlägt der Struktur-Test fehl. Andere Tests, die dieses Element brauchen, verwenden das tatsächliche Element.
                    Erwartet:\tpublic int publicFeld
                    Tatsächlich:\tpublic int publicField
                    """);
            assertThat(attribute(modifiers, "text", int.class, "private")).hasToString("""
                    ⚠️ ABWEICHUNG in BaseFixtures$Modifiers ⚠️
                    Deshalb schlägt der Struktur-Test fehl.
                    Erwartet:\tprivate int text
                    Tatsächlich:\tprivate String text
                    Typ passt nicht: Tests, die den erwarteten Typ brauchen, schlagen fehl
                    """);
            assertThat(attribute(modifiers, "ghostAttribute", int.class, "public")).hasToString("""
                    ❌ FEHLT in BaseFixtures$Modifiers ❌
                    Auch andere Tests, die dieses Element brauchen, schlagen fehl.
                    Erwartet:\tpublic int ghostAttribute
                    """);
        }

        @Test
        void syntheticFieldsAreNoCandidates() {
            TestClassWrapper<Object> inner = TestClassWrapper.base("Inner", "public");
            // the reference to the enclosing instance is the synthetic field this$0
            assertThat(attribute(inner, "this$1", BaseFixtures.class).getOverallExistence()).isEqualTo(MISSING);
        }

        /** Two wrappers for similar names; "countrr" is as close to "counter" as to "countr". */
        static class Similar extends TestClassWrapper<Object> {
            final AttributeWrapper<Object, Integer> counter = new AttributeWrapper<>(this, "counter", int.class, "private");
            final AttributeWrapper<Object, Integer> countrr = new AttributeWrapper<>(this, "countrr", int.class, "private");

            Similar() {
                super("BaseFixtures$Similar", PKG, "public", "static");
            }
        }

        @Test
        void fieldExpectedByAnotherWrapperIsNotTaken() { // docs/matching.md, section "Claiming"
            Similar similar = new Similar();
            assertThat(similar.countrr.getActualName()).isEqualTo("countr");
            assertThat(similar.counter.getActualName()).isEqualTo("counter");

            // without the other wrapper, the tie is broken by name: "counter" < "countr"
            TestClassWrapper<Object> alone = TestClassWrapper.base("Similar", "public", "static");
            assertThat(attribute(alone, "countrr", int.class, "private").getActualName()).isEqualTo("counter");
        }
    }

    @Nested
    class ClosestName {

        private final TestClassWrapper<Object> stock = feedback("Stock");

        private TestClassWrapper<Object> feedback(String name) {
            return new TestClassWrapper<>("FeedbackFixtures$" + name, TestClassWrapper.PKG, "public", "static");
        }

        private <V> String report(ClassWrapper<Object> parent, String name, Class<V> type) {
            return attribute(parent, name, type, "private").toString();
        }

        @BeforeEach
        void english() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        }

        @Test
        void closestNameIsShown() {
            assertThat(report(stock, "counter", int.class)).isEqualTo("""
                    ❌ MISSING in FeedbackFixtures$Stock ❌
                    Other tests that need this element fail as well.
                    Expect:\tprivate int counter
                    Closest:\tcount (29 % of the name differs, up to 20 % counts as a typo)
                    """);
        }

        @Test
        void limitIsInclusive() {
            assertThat(report(stock, "name", String.class))
                    .endsWith("Closest:\tnote (50 % of the name differs, up to 20 % counts as a typo)\n");
            assertThat(report(stock, "label", String.class)).contains("MISSING").doesNotContain("Closest");
        }

        @Test
        void otherTypeIsNotShown() {
            assertThat(report(stock, "counter", boolean.class)).contains("MISSING").doesNotContain("Closest");
        }

        /** Two expected attributes for the only one of the student: {@code counts} finds {@code count}. */
        static class Counters extends TestClassWrapper<Object> {
            final AttributeWrapper<Object, Integer> counter = new AttributeWrapper<>(this, "counter", int.class, "private");
            final AttributeWrapper<Object, Integer> counts = new AttributeWrapper<>(this, "counts", int.class, "private");

            Counters() {
                super("FeedbackFixtures$Single", PKG, "public", "static");
            }
        }

        @Test
        void attributeOfAnotherWrapperIsNotShown() {
            Counters both = new Counters();
            assertThat(both.counter.toString()).contains("MISSING").doesNotContain("Closest");
            assertThat(both.counts.getActualName()).isEqualTo("count");
            assertThat(report(feedback("Single"), "counter", int.class)).contains("Closest:\tcount (29 %");
        }

        /** Two expected attributes with unrelated names: neither hides a name from the other. */
        static class Unrelated extends TestClassWrapper<Object> {
            final AttributeWrapper<Object, Integer> counter = new AttributeWrapper<>(this, "counter", int.class, "private");
            final AttributeWrapper<Object, String> other = new AttributeWrapper<>(this, "note", String.class, "private");

            Unrelated() {
                super("FeedbackFixtures$Stock", PKG, "public", "static");
            }
        }

        @Test
        void otherWrappersOnlyHideNamesTheyAccept() {
            assertThat(new Unrelated().counter.toString()).contains("Closest:\tcount (29 %");
        }

        @Test
        void smallerDistanceWinsOverTheAlphabet() {
            assertThat(report(stock, "countxyle", int.class)).contains("Closest:\tcountable (23 %");
        }

        @Test
        void foundElementWithoutStaticHasNoClosestName() {
            LevenshteinSettings.setUnexpectedModifiers(LevenshteinSettings.UnexpectedModifiers.IGNORE);
            assertThat(attribute(stock, "count", int.class, "private", "static").toString())
                    .contains("MISSING").doesNotContain("Closest");
        }

        @Test
        void thresholdIsShown() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.DEUTSCH);
            LevenshteinSettings.setAttributeNameDeviationThreshold(10);
            assertThat(report(stock, "counter", int.class)).endsWith(
                    "Am ähnlichsten:\tcount (29 % des Namens weichen ab, bis 10 % gelten als Tippfehler)\n");
        }

        @Test
        void missingClassOrTypeHasNoClosestName() {
            TestClassWrapper<Object> ghost = feedback("DoesNotExistAtAll");
            assertThat(report(ghost, "counter", int.class)).contains("MISSING").doesNotContain("Closest");
            AttributeWrapper<Object, Object> typed =
                    new AttributeWrapper<>(stock, "counter", ghost, "private");
            assertThat(typed.toString()).contains("MISSING").doesNotContain("Closest");
        }
    }

    @Nested
    class Values {

        @Test
        void valueOfTheDefaultInstanceCanBeReadAndWritten() {
            AttributeWrapper<Object, String> text = attribute(modifiers, "text", String.class, "private");
            assertThat(text.getValue()).isEqualTo("start");
            text.setValue("changed");
            assertThat(text.getValue()).isEqualTo("changed");
            assertThat(text.getValue(modifiers.getObj())).isEqualTo("changed");
            assertThat(text.getValue(modifiers.newObj())).isEqualTo("start");
        }

        @Test
        void valueOfAGivenInstanceCanBeReadAndWritten() {
            AttributeWrapper<Object, Integer> field = attribute(modifiers, "privateField", int.class, "private");
            Object obj = new BaseFixtures.Modifiers();
            field.setValue(obj, 42);
            assertThat(field.getValue(obj)).isEqualTo(42);
            assertThat(field.getValue()).isZero();
        }

        @Test
        void staticAttributesNeedNoInstance() {
            TestClassWrapper<Object> notInstantiable = TestClassWrapper.base("NotInstantiable", "public", "static");
            AttributeWrapper<Object, Integer> counter = attribute(notInstantiable, "counter", int.class, "private static");
            assertThat(counter.getValue()).isEqualTo(5);
            try {
                counter.setValue(9);
                assertThat(counter.getValue()).isEqualTo(9);
            }
            finally {
                counter.setValue(5);
            }
            // an instance attribute of that class needs the (throwing) constructor
            AttributeWrapper<Object, Integer> value = attribute(notInstantiable, "value", int.class, "private");
            assertThatThrownBy(value::getValue).isInstanceOf(AssertionError.class);
        }

        @Test
        void finalAttributeCannotBeSet() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            AttributeWrapper<Object, Integer> fixed = attribute(modifiers, "finalField", int.class, "public final");
            Object obj = modifiers.newObj();
            assertThatThrownBy(() -> fixed.setValue(obj, 2))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("Cannot set value of attribute finalField")
                    .hasMessageContaining("declared final");
            assertThat(fixed.getValue(obj)).isEqualTo(1);
        }

        @Test
        void valueOfAnotherTypeCannotBeSet() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            AttributeWrapper<Object, Integer> field = attribute(modifiers, "publicField", int.class, "public");
            assertThatThrownBy(() -> field.setValue(modifiers.newObj(), "seven"))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("Could not set value of attribute 'publicField'");
        }

        @Test
        void numbersAreConvertedToTheFieldType() {
            AttributeWrapper<Object, Long> field = attribute(modifiers, "publicField", long.class, "public");
            Object obj = modifiers.newObj();
            field.setValue(obj, 12L);
            assertThat(((BaseFixtures.Modifiers) obj).publicField).isEqualTo(12);
            assertThat(field.getValue(obj)).isEqualTo(12L);
            field.setValue(obj, 'A'); // a char is no number: reflection widens it
            assertThat(field.getValue(obj)).isEqualTo(65L);
        }

        @Test
        void objectOfAnotherClassHasNoAttribute() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            AttributeWrapper<Object, String> text = attribute(modifiers, "text", String.class, "private");
            Object other = new BaseFixtures.Constants() { };
            String expected = "Class " + other.getClass().getSimpleName()
                    + " does not extend BaseFixtures$Modifiers, so it has no attribute text.";
            assertThatThrownBy(() -> text.getValue(other)).isInstanceOf(AssertionError.class).hasMessage(expected);
            assertThatThrownBy(() -> text.setValue(other, "x")).isInstanceOf(AssertionError.class).hasMessage(expected);
        }

        @Test
        void missingDefaultObjectIsNoObjectOfAnotherClass() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            ClassWrapper<Object> noObject = new ClassWrapper<>("BaseFixtures$Modifiers",
                    "io.github.valentinherrmann.levenshtein.fixtures", "public", "static") {
                @Override
                public Object getObj(boolean forceNew) {
                    return null;
                }
            };
            AttributeWrapper<Object, String> text = attribute(noObject, "text", String.class, "private");
            assertThatThrownBy(text::getValue).isInstanceOf(AssertionError.class).hasMessageNotContaining("does not extend");
        }

        @Test
        void valueThatDoesNotFitTheExpectedTypeIsNamed() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            AttributeWrapper<Object, Byte> field = attribute(modifiers, "publicField", byte.class, "public");
            BaseFixtures.Modifiers obj = new BaseFixtures.Modifiers();
            obj.publicField = 1000;
            assertThatThrownBy(() -> field.getValue(obj))
                    .isInstanceOf(AssertionError.class)
                    .hasMessage("The value 1000 (type Integer) of attribute publicField in BaseFixtures$Modifiers "
                            + "cannot be converted to the expected type byte.");
            obj.publicField = 7;
            assertThat(field.getValue(obj)).isEqualTo((byte) 7);
        }

        @Test
        void valueThatDoesNotFitTheFieldIsNamed() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            AttributeWrapper<Object, Integer> field = attribute(modifiers, "publicField", int.class, "public");
            BaseFixtures.Modifiers obj = new BaseFixtures.Modifiers();
            assertThatThrownBy(() -> field.setValue(obj, 1.0E300))
                    .isInstanceOf(AssertionError.class)
                    .hasMessage("The value 1.0E300 does not fit the type int of attribute publicField in "
                            + "BaseFixtures$Modifiers.");
            assertThat(obj.publicField).isZero();
        }

        @Test
        void missingAttributeCannotBeUsed() {
            AttributeWrapper<Object, Integer> ghost = attribute(modifiers, "ghostAttribute", int.class, "private");
            assertThatThrownBy(ghost::getValue).isInstanceOf(AssertionError.class);
            assertThatThrownBy(() -> ghost.setValue(1)).isInstanceOf(AssertionError.class);
        }
    }

    @Nested
    class InaccessibleFields { // fields of java.base cannot be made accessible: the getter is used instead

        private final TestClassWrapper<Object> thread = new TestClassWrapper<>("Thread", "java.lang", "public");

        @Test
        void getterIsUsedIfTheFieldIsInaccessible() {
            AttributeWrapper<Object, String> name = attribute(thread, "name", String.class, "private volatile");
            assertThat(name.getOverallExistence()).isEqualTo(EXACT);
            assertThat(name.getValue(new Thread("worker"))).isEqualTo("worker");
        }

        @Test
        void isGetterIsUsedForBooleans() {
            AttributeWrapper<Object, Boolean> interrupted = attribute(thread, "interrupted", boolean.class, "volatile");
            Thread t = new Thread("worker");
            assertThat(interrupted.getValue(t)).isFalse();
            t.interrupt();
            assertThat(t.isInterrupted()).isTrue();
            assertThat(interrupted.getValue(t)).isTrue();
        }

        @Test
        void inaccessibleFieldWithoutGetterFails() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            AttributeWrapper<Object, Long> eetop = attribute(thread, "eetop", long.class, "private volatile");
            assertThatThrownBy(() -> eetop.getValue(new Thread("worker")))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("Could not access value of attribute 'eetop' in Thread")
                    .hasMessageContaining("InaccessibleObjectException");
        }
    }

    /** #56: arrays of the wrapper type; #53: more general types. */
    @Nested
    class DeviatingTypes {

        private final TestClassWrapper<Object> boxed = new TestClassWrapper<>("TypeFixtures$BoxedArrays", TestClassWrapper.PKG, "public", "static");

        @Test
        void arrayOfTheWrapperTypeIsConverted() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            AttributeWrapper<Object, boolean[]> flags = attribute(boxed, "flags", boolean[].class, "private");
            assertThat(flags.getOverallExistence()).isEqualTo(DEVIATES);
            assertThat(flags.toString()).contains("private boolean[] flags").contains("private Boolean[] flags")
                    .doesNotContain("type does not match");
            TypeFixtures.BoxedArrays obj = new TypeFixtures.BoxedArrays();
            flags.setValue(obj, new boolean[]{true, false});
            assertThat(obj.getFlags()).containsExactly(true, false);
            assertThat(flags.getValue(obj)).containsExactly(true, false);
            flags.setValue(obj, null);
            assertThat(flags.getValue(obj)).isNull();

            AttributeWrapper<Object, boolean[][]> grid = attribute(boxed, "grid", boolean[][].class, "private");
            grid.setValue(obj, new boolean[][]{{true}, {}});
            assertThat(grid.getValue(obj)).isDeepEqualTo(new boolean[][]{{true}, {}});
        }

        @Test
        void nullElementsFailReadably() {
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            TypeFixtures.BoxedArrays obj = new TypeFixtures.BoxedArrays();
            assertThatThrownBy(() -> attribute(boxed, "numbers", int[].class, "private").getValue(obj))
                    .isInstanceOf(AssertionError.class)
                    .hasMessage("The value [1, null] (type Integer[]) of attribute numbers in TypeFixtures$BoxedArrays cannot be converted to the expected type int[].");
            TestClassWrapper<Object> primitive = new TestClassWrapper<>("TypeFixtures$PrimitiveArrays", TestClassWrapper.PKG, "public", "static");
            AttributeWrapper<Object, Boolean[]> flags = attribute(primitive, "flags", Boolean[].class, "private");
            assertThat(flags.getValue()).containsExactly(true);
            assertThatThrownBy(() -> flags.setValue(new Boolean[]{true, null}))
                    .isInstanceOf(AssertionError.class)
                    .hasMessage("The value [true, null] does not fit the type boolean[] of attribute flags in TypeFixtures$PrimitiveArrays.");
        }

        @Test
        void arrayOfAnotherNumericTypeStaysMissing() {
            AttributeWrapper<Object, int[]> wide = attribute(boxed, "wide", int[].class, "private");
            assertThat(wide.getOverallExistence()).isEqualTo(MISSING);
        }

        @Test
        void numberForAMoreGeneralAttributeHasTheExpectedType() {
            TestClassWrapper<Object> general = new TestClassWrapper<>("TypeFixtures$GeneralPrice", TestClassWrapper.PKG, "public", "static");
            AttributeWrapper<Object, Double> price = attribute(general, "price", double.class, "private");
            assertThat(price.getOverallExistence()).isEqualTo(DEVIATES);
            TypeFixtures.GeneralPrice obj = new TypeFixtures.GeneralPrice();
            price.setValue(obj, 3);
            assertThat(obj.getPrice()).isEqualTo(3.0);
            assertThat(price.getValue(obj)).isEqualTo(3.0);
            LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
            AttributeWrapper<Object, Integer> whole = attribute(general, "price", int.class, "private");
            assertThatThrownBy(() -> whole.setValue(obj, 2.5)).isInstanceOf(AssertionError.class)
                    .hasMessage("The value 2.5 does not fit the type int of attribute price in TypeFixtures$GeneralPrice.");
        }
    }
}
