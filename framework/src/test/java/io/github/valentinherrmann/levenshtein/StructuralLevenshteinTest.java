package io.github.valentinherrmann.levenshtein;

import static io.github.valentinherrmann.levenshtein.StructuralLevenshtein.DetailLevel.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.engine.support.descriptor.UriSource;
import org.junit.platform.testkit.engine.EngineTestKit;

/**
 * Tests of the generated structural tests in {@link StructuralLevenshtein}.
 */
class StructuralLevenshteinTest {

    /** A class with a constructor, an existing and a missing attribute, and a method. */
    static class Members extends TestClassWrapper<Object> {
        final ConstructorWrapper<Object> constructor = new ConstructorWrapper<>(this, "public");
        final AttributeWrapper<Object, Integer> publicField = new AttributeWrapper<>(this, "publicField", int.class, "public");
        final AttributeWrapper<Object, Integer> ghost = new AttributeWrapper<>(this, "ghostAttribute", int.class, "private");
        final MethodWrapper<Object, String> describe = new MethodWrapper<>(this, "describe", String.class, "public");

        Members() {
            super("BaseFixtures$Modifiers", PKG, "public", "static");
        }
    }

    /** A class whose members all exist exactly. */
    static class Complete extends TestClassWrapper<Object> {
        final AttributeWrapper<Object, Integer> publicField = new AttributeWrapper<>(this, "publicField", int.class, "public");

        Complete() {
            super("BaseFixtures$Modifiers", PKG, "public", "static");
        }
    }

    @AfterEach
    void resetSettings() {
        LevenshteinSettings.reset();
    }

    private static List<String> names(List<DynamicTest> tests) {
        return tests.stream().map(DynamicTest::getDisplayName).toList();
    }

    private static void execute(DynamicTest test) throws Throwable {
        test.getExecutable().execute();
    }

    @Test
    void oneTestForEverything() {
        List<DynamicTest> tests = StructuralLevenshtein.structuralTestFactory(ONE_FOR_EVERYTHING, new Members(), new Complete());
        assertThat(names(tests)).containsExactly("Structural[all]");
        assertThatThrownBy(() -> execute(tests.getFirst()))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("ghostAttribute")
                .hasMessageNotContaining("publicField");
    }

    @Test
    void oneTestPerMemberNamesEachMember() {
        List<DynamicTest> tests = StructuralLevenshtein.structuralTestFactory(ONE_PER_MEMBER, new Members());
        assertThat(names(tests)).containsExactly(
                "Class[BaseFixtures$Modifiers]",
                "Constructor[" + new Members().constructor.expectedToString() + "]",
                "Attribute[BaseFixtures$Modifiers.publicField]",
                "Attribute[BaseFixtures$Modifiers.ghostAttribute]",
                "Method[BaseFixtures$Modifiers.public String describe()]");
    }

    @Test
    void onlyTheTestOfTheMissingMemberFails() throws Throwable {
        List<DynamicTest> tests = StructuralLevenshtein.structuralTestFactory(ONE_PER_MEMBER, new Members());
        execute(tests.get(0));
        execute(tests.get(1));
        execute(tests.get(2));
        assertThatThrownBy(() -> execute(tests.get(3))).isInstanceOf(AssertionError.class);
        execute(tests.get(4));
    }

    @Test
    void duplicateGroupNamesAreNumbered() {
        List<DynamicTest> tests = StructuralLevenshtein.structuralTestFactory(ONE_PER_CLASS,
                new Complete(), new Complete(), new Complete());
        assertThat(names(tests)).containsExactly(
                "Structural[BaseFixtures$Modifiers]",
                "Structural[BaseFixtures$Modifiers] #2",
                "Structural[BaseFixtures$Modifiers] #3");
    }

    @Test
    void completeClassPasses() {
        for (StructuralLevenshtein.DetailLevel level : StructuralLevenshtein.DetailLevel.values()) {
            for (DynamicTest test : StructuralLevenshtein.structuralTestFactory(level, new Complete())) {
                assertThatCode(() -> execute(test)).as(level + " " + test.getDisplayName()).doesNotThrowAnyException();
            }
        }
    }

    @Test
    void templateReportsDeviationsAndMissingElements() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        TestClassWrapper<Object> parent = TestClassWrapper.base("Modifiers", "public", "static");
        AttributeWrapper<Object, Integer> exact = new AttributeWrapper<>(parent, "publicField", int.class, "public");
        AttributeWrapper<Object, Integer> deviating = new AttributeWrapper<>(parent, "publicFeld", int.class, "public");
        AttributeWrapper<Object, Integer> missing = new AttributeWrapper<>(parent, "ghostAttribute", int.class, "public");
        assertThatCode(() -> StructuralLevenshtein.structuralTestTemplate(List.of(exact))).doesNotThrowAnyException();
        assertThatThrownBy(() -> StructuralLevenshtein.structuralTestTemplate(List.of(exact, deviating, missing)))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("DEVIATION")
                .hasMessageContaining("publicFeld")
                .hasMessageContaining("MISSING")
                .hasMessageContaining("ghostAttribute");
    }

    private static String message(List<? extends Wrapper<?>> wrappers) {
        return org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class,
                () -> StructuralLevenshtein.structuralTestTemplate(wrappers)).getMessage();
    }

    private static AttributeWrapper<Object, Integer> field(TestClassWrapper<Object> parent, String name) {
        return new AttributeWrapper<>(parent, name, int.class, "public");
    }

    @Test
    void groupsSayHowManyElementsAreCorrect() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        TestClassWrapper<Object> parent = TestClassWrapper.base("Modifiers", "public", "static");
        List<AttributeWrapper<Object, Integer>> group =
                List.of(field(parent, "publicField"), field(parent, "publicFeld"), field(parent, "ghostAttribute"));
        assertThat(message(group)).startsWith(
                "\nThis test checks 3 elements together (1 of them correct) and passes only if all are correct.\n\n⚠️");
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.DEUTSCH);
        assertThat(message(group)).startsWith("\nDieser Test prüft 3 Elemente gemeinsam (1 davon korrekt) und besteht "
                + "nur, wenn alle korrekt sind.\n\n⚠️");
    }

    @Test
    void hintIsShownAsWritten() {
        LevenshteinSettings.setModifierHint(LevenshteinSettings.ElementKind.ATTRIBUTE, "private", "50% %n %s");
        TestClassWrapper<Object> parent = TestClassWrapper.base("Modifiers", "public", "static");
        AttributeWrapper<Object, Integer> field = new AttributeWrapper<>(parent, "publicField", int.class, "private");
        assertThat(message(List.of(field))).contains(": 50% %n %s\n");
    }

    @Test
    void singleElementHasNoGroupLine() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        TestClassWrapper<Object> parent = TestClassWrapper.base("Modifiers", "public", "static");
        assertThat(message(List.of(field(parent, "publicFeld")))).startsWith("\n⚠️").doesNotContain("together");
        DynamicTest ghost = StructuralLevenshtein.structuralTestFactory(ONE_PER_MEMBER, new Members()).get(3);
        assertThatThrownBy(() -> execute(ghost))
                .hasMessageContaining("ghostAttribute").hasMessageNotContaining("together");
    }

    @Test
    void failedChecksAreNotCorrect() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        TestClassWrapper<Object> parent = TestClassWrapper.base("Modifiers", "public", "static");
        AttributeWrapper<Object, Object> broken = new AttributeWrapper<>(parent, "publicField",
                (java.util.function.Supplier<ClassWrapper<Object>>) () -> null, "public");
        assertThat(message(List.of(field(parent, "publicField"), broken)))
                .contains("2 elements together (1 of them correct)")
                .contains("could not be checked");
    }

    @Test
    void everyDetailLevelWithGroupsHasTheLine() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        DynamicTest perClass = StructuralLevenshtein.structuralTestFactory(ONE_PER_CLASS, new Members()).getFirst();
        assertThatThrownBy(() -> execute(perClass)).hasMessageContaining("5 elements together (4 ");
        DynamicTest attributes = StructuralLevenshtein
                .structuralTestFactory(ONE_PER_MEMBER_CATEGORY, new Members()).stream()
                .filter(t -> t.getDisplayName().startsWith("Attributes")).findFirst().orElseThrow();
        assertThatThrownBy(() -> execute(attributes)).hasMessageContaining("2 elements together (1 ");
    }

    /** One factory of each kind, run by {@link #reported(Class)}, not as a test class of its own. */
    static class PositionFactory {
        @TestFactory
        List<DynamicTest> structure() {
            return StructuralLevenshtein.structuralTestFactory(ONE_PER_MEMBER_CATEGORY, new Complete());
        }
    }

    static class NameFactory {
        @TestFactory
        List<DynamicTest> structure() {
            return StructuralLevenshtein.namedStructuralTestFactory(ONE_PER_MEMBER_CATEGORY, new Complete());
        }
    }

    /** The generated tests as the build tools see them. */
    private static List<TestDescriptor> reported(Class<?> testClass) {
        return EngineTestKit.engine("junit-jupiter").selectors(DiscoverySelectors.selectClass(testClass)).execute()
                .testEvents().succeeded().stream().map(event -> event.getTestDescriptor()).toList();
    }

    /** Artemis stores points and visibility by name, and running exercises use the newest release (#77). */
    @Test
    void reportedNamesOfRunningExercisesDoNotChange() {
        for (StructuralLevenshtein.DetailLevel level : StructuralLevenshtein.DetailLevel.values()) {
            assertThat(StructuralLevenshtein.structuralTestFactory(level, new Members()))
                    .allSatisfy(test -> assertThat(test.getTestSourceUri()).isEmpty());
            assertThat(StructuralLevenshtein.structuralTestFactory(level, false, new Members()))
                    .allSatisfy(test -> assertThat(test.getTestSourceUri()).isEmpty());
        }
        List<TestDescriptor> tests = reported(PositionFactory.class);
        // Surefire reports the legacy name if the source is a method, Gradle the display name
        assertThat(tests).extracting(TestDescriptor::getLegacyReportingName)
                .containsExactly("structure()[1]", "structure()[2]");
        assertThat(tests).allSatisfy(test -> assertThat(test.getSource()).containsInstanceOf(MethodSource.class));
        assertThat(tests).extracting(TestDescriptor::getDisplayName)
                .containsExactly("Class[BaseFixtures$Modifiers]", "Attributes[BaseFixtures$Modifiers]");
    }

    @Test
    void namedTestsAreReportedByNameInBothBuildTools() {
        for (StructuralLevenshtein.DetailLevel level : StructuralLevenshtein.DetailLevel.values()) {
            List<DynamicTest> named =
                    StructuralLevenshtein.namedStructuralTestFactory(level, new Members(), new Complete(), new Complete());
            assertThat(names(named)).isEqualTo(names(StructuralLevenshtein.structuralTestFactory(level,
                    new Members(), new Complete(), new Complete()))).doesNotHaveDuplicates();
        }
        List<TestDescriptor> tests = reported(NameFactory.class);
        // Surefire reports the display name if the source is neither a method nor a class
        assertThat(tests).allSatisfy(test -> assertThat(test.getSource()).containsInstanceOf(UriSource.class));
        assertThat(tests).extracting(TestDescriptor::getDisplayName)
                .containsExactly("Class[BaseFixtures$Modifiers]", "Attributes[BaseFixtures$Modifiers]");
    }

    @Test
    void namedTestsCheckTheirElements() throws Throwable {
        List<DynamicTest> tests = StructuralLevenshtein.namedStructuralTestFactory(ONE_PER_MEMBER, new Members());
        execute(tests.get(2));
        assertThatThrownBy(() -> execute(tests.get(3)))
                .isInstanceOf(AssertionError.class).hasMessageContaining("ghostAttribute");
    }
}
