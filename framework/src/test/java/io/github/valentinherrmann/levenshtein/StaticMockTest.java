package io.github.valentinherrmann.levenshtein;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.valentinherrmann.levenshtein.fixtures.Initialisers;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.ChildTools;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.ForgotStatic;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Input;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.InputUser;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Level;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.OtherTypes;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Pair;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Nesting;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.ParentTools;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Shapes;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Source;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Title;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Tools;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Top;
import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Untouched;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.lang.ref.Reference;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;

/**
 * {@link StaticMock}s and the code that puts them into a class.
 */
class StaticMockTest {

    private static final String FIXTURES = MockTest.PKG + ".StaticFixtures$";

    private final MockTest.W<Object> tools = fixture("Tools");
    private final MethodWrapper<Object, String> normalise = method(tools, "normalize", String.class, String.class);
    private final MethodWrapper<Object, String> normaliseWithLength =
            method(tools, "normalise", String.class, String.class, int.class);
    private final MethodWrapper<Object, List> normaliseAll = method(tools, "normaliseAll", List.class, List.class);
    private final MethodWrapper<Object, Long> factorial = method(tools, "factorial", long.class, int.class);
    private final MethodWrapper<Object, Void> log = method(tools, "log", void.class, String.class);
    private final MethodWrapper<Object, Integer> sum = method(tools, "sum", int.class, int[].class);

    private static MockTest.W<Object> fixture(String name) {
        return new MockTest.W<>("StaticFixtures$" + name, MockTest.PKG, "public", "static");
    }

    private static <R> MethodWrapper<Object, R> method(ClassWrapper<Object> owner, String name, Class<R> type,
                                                       Class<?>... parameters) {
        return new MethodWrapper<>(owner, name, type, parameters, "public", "static");
    }

    private static <R> MethodWrapper<Object, R> privateMethod(ClassWrapper<Object> owner, String name,
                                                              Class<R> type, Class<?>... parameters) {
        return new MethodWrapper<>(owner, name, type, parameters, "private", "static");
    }

    @BeforeEach
    void english() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
    }

    @AfterEach
    void endMocks() {
        StaticStateReset.resetAll();
        LevenshteinSettings.reset();
    }

    private static void assertEnded(Runnable use, Class<?> mocked) {
        assertThatThrownBy(use::run).isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage("The static mock of " + mocked.getName() + " has ended (close(), another mockStatic() of"
                        + " the class, or the end of its test). Call mockStatic() in the test or in @BeforeEach.");
    }

    @Test
    void overriddenMethodIsReplacedAndCounted() {
        StaticMock<Object> mock = tools.mockStatic().override(normalise, args -> "x" + args[0]);

        assertThat(Tools.normaliseAll(List.of("a", "b"))).containsExactly("xa", "xb");

        assertThat(mock.callCount(normalise)).isEqualTo(2);
        assertThat(mock.calls(normalise)).containsExactly(new Object[] {"a"}, new Object[] {"b"});
        assertThat(mock.callCount(normaliseAll)).isEqualTo(1);
    }

    @Test
    void methodsWithoutOverrideRunTheStudentsCode() {
        List<String> expected = Tools.normaliseAll(List.of(" A ", "B"));
        StaticMock<Object> mock = tools.mockStatic();

        assertThat(Tools.normaliseAll(List.of(" A ", "B"))).isEqualTo(expected).containsExactly("a", "b");

        mock.assertCalled(normalise, 2);
    }

    @Test
    void callsThroughReferencesLambdasAndPoolThreadsAreSeen() throws Exception {
        StaticMock<Object> mock = tools.mockStatic().override(normalise, args -> "x" + args[0]);

        assertThat(Tools.viaReference(List.of("a", "b"))).containsExactly("xa", "xb");
        assertThat(Tools.viaLambda(List.of("c"))).containsExactly("xc");
        mock.assertCalled(normalise, 3);
        mock.resetCalls();

        assertThat(Tools.inPool("p")).isEqualTo("xp");
        mock.assertCalled(normalise, 200);
    }

    @Test
    void onlyTheMatchingOverloadIsReplaced() {
        StaticMock<Object> mock = tools.mockStatic().returning(normalise, "replaced");

        assertThat(Tools.normalise("abc", 2)).isEqualTo("ab");
        assertThat(Tools.normalise("abc")).isEqualTo("replaced");

        mock.assertCalled(normalise, 1);
        mock.assertCalled(normaliseWithLength, 1);
    }

    @Test
    void privateMethodWithWideParametersCanBeReplaced() {
        MethodWrapper<Object, Double> half = privateMethod(tools, "half", double.class, double.class, long.class);
        StaticMock<Object> mock = tools.mockStatic().returning(half, 7);

        assertThat(Tools.callHalf(1)).isEqualTo(7.0);
        assertThat(mock.calls(half)).containsExactly(new Object[] {1.0, 1L});
    }

    @Test
    void everyRecursiveCallCounts() {
        StaticMock<Object> mock = tools.mockStatic();

        assertThat(Tools.factorial(5)).isEqualTo(120);

        mock.assertCalled(factorial, 5);
    }

    @Test
    void functionMayCallTheOriginal() {
        StaticMock<Object> mock = tools.mockStatic()
                .override(factorial, args -> (long) factorial.invoke(args) + 1);

        assertThat(Tools.factorial(5)).isEqualTo(121);
        mock.assertCalled(factorial, 1);

        assertThat(Tools.factorial(5)).isEqualTo(121);
        mock.assertCalled(factorial, 2);
    }

    @Test
    void exceptionOfAFunctionLeavesTheMethod() {
        StaticMock<Object> mock = tools.mockStatic().override(factorial, args -> {
            throw new IllegalStateException("boom");
        });

        assertThatThrownBy(() -> Tools.factorial(1)).isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage("boom");
        assertThatThrownBy(() -> Tools.factorial(1)).hasMessage("boom");

        mock.assertCalled(factorial, 2);
    }

    @Test
    void voidMethodAndNullForAPrimitive() {
        int logged = Tools.logged;
        StaticMock<Object> mock = tools.mockStatic().returning(log, "ignored").returning(sum, null);

        Tools.log("a");

        assertThat(Tools.logged).isEqualTo(logged);
        mock.assertCalled(log, 1);
        assertThatThrownBy(() -> Tools.sum(new int[] {1})).isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage("The override of public static int sum(int[]) returned null, but the method returns int.");
        mock.returning(sum, "text");
        assertThatThrownBy(() -> Tools.sum(new int[] {1})).isInstanceOf(AssertionError.class);
    }

    @Test
    void othersReturnDefaults() {
        int logged = Tools.logged;
        StaticMock<Object> mock = tools.mockStatic().othersReturnDefaults();
        MockTest.W<Object> forgot = fixture("ForgotStatic");
        forgot.mockStatic().othersReturnDefaults();

        assertThat(Tools.sum(new int[] {1, 2})).isZero();
        assertThat(Tools.normaliseAll(List.of("a"))).isNull();
        Tools.log("a");
        assertThat(Tools.logged).isEqualTo(logged);
        mock.assertCalled(sum, 1);
        mock.assertCalled(normaliseAll, 1);
        mock.assertCalled(log, 1);
        assertThat(new ForgotStatic().twice(" a ")).isEqualTo("aa");
        assertThat(ForgotStatic.suffix()).isNull();
    }

    @Test
    void argumentsOfAnotherTypeAreConverted() {
        MethodWrapper<Object, Long> ofLong = method(tools, "factorial", long.class, long.class);
        List<Object> seen = new ArrayList<>();
        StaticMock<Object> mock = tools.mockStatic().override(ofLong, args -> {
            seen.add(args[0]);
            return 7;
        });

        assertThat(Tools.factorial(3)).isEqualTo(7L);

        assertThat(seen).containsExactly(3L);
        assertThat(mock.calls(ofLong)).containsExactly(new Object[] {3L});
    }

    @Test
    void changedArrayArgumentReachesTheCaller() {
        StaticMock<Object> mock = tools.mockStatic().override(sum, args -> {
            ((int[]) args[0])[0] = 42;
            return 0;
        });
        int[] values = {1, 2};

        Tools.sum(values);

        assertThat(values).containsExactly(42, 2);
        assertThat(mock.calls(sum)).singleElement()
                .satisfies(args -> assertThat((int[]) args[0]).containsExactly(1, 2));
    }

    @Test
    void resultForAMoreGeneralReturnTypeHasTheExpectedType() {
        MockTest.W<Object> other = fixture("OtherTypes");
        MethodWrapper<Object, Double> price = method(other, "price", double.class);
        other.mockStatic().returning(price, 7);

        assertThat(OtherTypes.price()).isEqualTo(7.0);
        assertThat(OtherTypes.describePrice()).isEqualTo("7.0");
    }

    @Test
    void changesOfAConvertedArrayReachTheStudentsArray() {
        MockTest.W<Object> other = fixture("OtherTypes");
        MethodWrapper<Object, Void> flip = method(other, "flip", void.class, boolean[].class);
        List<Object> seen = new ArrayList<>();
        StaticMock<Object> mock = other.mockStatic().override(flip, args -> {
            seen.add(((boolean[]) args[0]).clone());
            ((boolean[]) args[0])[1] = true;
            return null;
        });
        Boolean[] flags = {false, false};

        OtherTypes.flip(flags);

        assertThat(flags).containsExactly(false, true);
        assertThat(seen).singleElement().isEqualTo(new boolean[] {false, false});
        assertThat(mock.calls(flip)).singleElement()
                .satisfies(args -> assertThat((boolean[]) args[0]).containsExactly(false, false));
        assertThat(OtherTypes.flipped(true)).isTrue(); // the student's flip does not run
    }

    @Test
    void arrayOfTheExpectedTypeIsPassedWithoutCopying() {
        List<Object> seen = new ArrayList<>();
        tools.mockStatic().override(sum, args -> {
            seen.add(args[0]);
            return 0;
        });
        int[] large = new int[1_000_000];

        Tools.sum(large);

        assertThat(seen).hasSize(1);
        assertThat(seen.get(0) == large).isTrue();
    }

    @Test
    void forgottenStaticIsStillReplaced() {
        MockTest.W<Object> forgot = fixture("ForgotStatic");
        MethodWrapper<Object, String> strip = method(forgot, "normalise", String.class, String.class);
        StaticMock<Object> mock = forgot.mockStatic().returning(strip, "x");

        assertThat(new ForgotStatic().twice("a")).isEqualTo("xx");
        mock.assertCalled(strip, 2);

        LevenshteinSettings.setUnexpectedModifiers(LevenshteinSettings.UnexpectedModifiers.IGNORE);
        MethodWrapper<Object, String> strict = method(forgot, "normalise", String.class, String.class);
        assertThatThrownBy(() -> forgot.mockStatic().returning(strict, "y")).isInstanceOf(AssertionError.class)
                .hasMessage(missingMethod("public static String normalise(String)", "StaticFixtures$ForgotStatic"));
    }

    @Test
    void interfacesEnumsAndRecords() {
        MockTest.W<Object> shapes = new MockTest.W<>("StaticFixtures$Shapes", MockTest.PKG, "public");
        MethodWrapper<Object, Integer> square = privateMethod(shapes, "square", int.class, int.class);
        MockTest.W<Object> level = fixture("Level");
        MethodWrapper<Object, Object> parse =
                method(level, "parse", (Class) Level.class, String.class);
        MockTest.W<Object> pair = fixture("Pair");
        MethodWrapper<Object, Object> of = method(pair, "of", (Class) Pair.class, int.class);
        StaticMock<Object> shapesMock = shapes.mockStatic().returning(square, 5);
        level.mockStatic().returning(parse, Level.LOW);
        pair.mockStatic().returning(of, new Pair(1, 2));

        assertThat(Shapes.area(3)).isEqualTo(5);
        shapesMock.assertCalled(square, 1);
        assertThat(Level.parse("HIGH")).isEqualTo(Level.LOW);
        assertThat(Pair.of(9)).isEqualTo(new Pair(1, 2));
    }

    @Test
    void mockObjectCallsReplacedStaticMethods() {
        MockTest.W<Object> forgot = fixture("ForgotStatic");
        MethodWrapper<Object, String> suffix = method(forgot, "suffix", String.class);
        MethodWrapper<Object, String> shout =
                new MethodWrapper<>(forgot, "shout", String.class, new Class<?>[] {String.class}, "public");
        Mock<Object> object = forgot.mock();
        StaticMock<Object> statics = forgot.mockStatic().returning(suffix, "?");

        assertThat(((ForgotStatic) object.obj()).shout("hi")).isEqualTo("hi?");

        object.assertCalled(shout, 1);
        statics.assertCalled(suffix, 1);
    }

    @Test
    void countFailureShowsTheCalls() {
        StaticMock<Object> mock = tools.mockStatic();
        Tools.normaliseAll(List.of("a", "b"));
        String count = "public static String normalise(String) in class StaticFixtures$Tools should be called"
                + " 1 time(s), but was called %d time(s).";

        assertThatThrownBy(() -> mock.assertCalled(normalise, 1, () -> "After normaliseAll:"))
                .isInstanceOf(AssertionError.class)
                .hasMessage("After normaliseAll:\n" + count.formatted(2) + "\nCalls: (\"a\"), (\"b\")");
        assertThatThrownBy(() -> mock.assertNotCalled(normalise))
                .hasMessage("public static String normalise(String) in class StaticFixtures$Tools should be called"
                        + " 0 time(s), but was called 2 time(s).\nCalls: (\"a\"), (\"b\")");

        for (int i = 0; i < 10; i++) {
            Tools.normalise("c");
        }
        assertThatThrownBy(() -> mock.assertCalled(normalise, 1)).hasMessage(count.formatted(12)
                + "\nCalls: (\"a\"), (\"b\")" + ", (\"c\")".repeat(8) + ", … (+2)");
    }

    @Test
    void resetCallsForgetsCallsButNotOverrides() {
        StaticMock<Object> mock = tools.mockStatic().returning(normalise, "x");
        Tools.normalise("a");

        mock.resetCalls();

        assertThat(mock.callCount(normalise)).isZero();
        assertThat(mock.calls(normalise)).isEmpty();
        assertThat(Tools.normalise("a")).isEqualTo("x");
    }

    private static String missingMethod(String signature, String owner) {
        return "Method " + signature + " in class " + owner + " is not implemented as expected.\n"
                + "--> See structural Tests for details about this.\n--> This may lead subsequent tests to fail.";
    }

    @Test
    void missingMethodAndClassFailAsUsual() {
        StaticMock<Object> mock = tools.mockStatic();
        MethodWrapper<Object, String> absent = method(tools, "absent", String.class);
        String expected = missingMethod("public static String absent()", "StaticFixtures$Tools");

        assertThatThrownBy(() -> mock.override(absent, args -> "x")).isInstanceOf(AssertionError.class)
                .hasMessage(expected);
        assertThatThrownBy(() -> mock.assertNotCalled(absent)).isInstanceOf(AssertionError.class)
                .hasMessage(expected);
        assertThatThrownBy(() -> mock.callCount(absent)).hasMessage(expected);
        assertThatThrownBy(() -> fixture("Nowhere").mockStatic()).isInstanceOf(AssertionError.class)
                .hasMessage("Class StaticFixtures$Nowhere in package " + MockTest.PKG
                        + " is not implemented as expected.\n--> See structural Tests for details about this.\n"
                        + "--> This may lead subsequent tests to fail.\n");
    }

    @Test
    void methodOfAnotherClassIsAnErrorOfTheTest() {
        MethodWrapper<Object, Integer> one = method(fixture("ParentTools"), "one", int.class);
        StaticMock<Object> child = fixture("ChildTools").mockStatic();

        assertThatThrownBy(() -> child.returning(one, 2)).isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage("public static int one() is declared in " + FIXTURES + "ParentTools, not in " + FIXTURES
                        + "ChildTools: call mockStatic() on the wrapper of the class that declares the method.");
    }

    @Test
    void inheritedMethodIsReplacedInItsOwnClass() {
        MockTest.W<Object> parent = fixture("ParentTools");
        parent.mockStatic().returning(method(parent, "one", int.class), 5);

        assertThat(ChildTools.two()).isEqualTo(6);
        assertThat(ParentTools.one()).isEqualTo(5);
    }

    @Test
    void classOfTheJdkIsRejected() {
        MockTest.W<Object> math = new MockTest.W<>("Math", "java.lang", "public", "final");

        assertThatThrownBy(math::mockStatic).isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage("mockStatic() only works for classes of the student code, not for java.lang.Math.");
    }

    @Test
    void staticAttributesKeepTheStudentsValue() {
        MockTest.W<Object> untouched = fixture("Untouched");
        untouched.mockStatic().returning(method(untouched, "normalise", String.class, String.class), "replaced");

        assertThat(Untouched.INITIAL).isEqualTo("initial");
    }

    @Test
    void brokenStaticInitializerIsReported() {
        MockTest.W<Object> broken = fixture("BrokenInitializer");
        String start = "Class StaticFixtures$BrokenInitializer cannot be used because the initialisation of its static"
                + " attributes fails. Error: ";

        for (int i = 0; i < 2; i++) { // the JVM reports the cause only once
            assertThatThrownBy(broken::mockStatic).isInstanceOf(AssertionError.class)
                    .hasMessage(start + "ExceptionInInitializerError: NumberFormatException: For input string: \"x\"");
        }
    }

    @Test
    void assertionErrorOfAStaticInitializerIsPassedOn() {
        MockTest.W<Object> failing = fixture("FailingAssertion");

        for (int i = 0; i < 2; i++) { // the JVM throws it only once
            assertThatThrownBy(failing::mockStatic).isExactlyInstanceOf(AssertionError.class)
                    .hasMessage("from the initialiser");
        }
    }

    @Test
    void argumentThatDoesNotFitFailsAnOverrideButIsKeptInTheCalls() {
        MethodWrapper<Object, Double> half = privateMethod(tools, "half", double.class, int.class, long.class);
        StaticMock<Object> mock = tools.mockStatic().returning(half, 7);

        assertThatThrownBy(() -> Tools.callHalf(2.5)).isInstanceOf(AssertionError.class)
                .hasMessage(Messages.CAST_FAILED.format("2.5", "Double", "int"));
        assertThat(mock.calls(half)).containsExactly(new Object[] {2.5, 1L});
    }

    @Test
    void staticAttributesOfOtherWrappedClassesKeepTheStudentsValue() {
        MockTest.W<Object> source = fixture("Source");
        MockTest.W<Object> wrapper1 = fixture("Title");
        source.mockStatic().returning(method(source, "clean", String.class, String.class), "MOCK");

        assertThat(Title.TITLE).isEqualTo("A");
        Reference.reachabilityFence(wrapper1); // the registry holds wrappers only weakly
    }

    @Test
    void failingInitialiserOfAnotherWrappedClassIsStillReported() {
        MockTest.W<Object> broken = fixture("BrokenElsewhere");
        MethodWrapper<Object, Integer> one = method(broken, "one", int.class);
        MockTest.W<Object> source = fixture("Source");
        source.mockStatic().returning(method(source, "clean", String.class, String.class), "1");

        // at its first use, as without a mock: the initialiser runs the student's code
        assertThatThrownBy(() -> one.invoke()).isInstanceOf(AssertionError.class)
                .hasMessage("Could not invoke the method 'one' in the class BrokenElsewhere because the static"
                        + " initialisation provoked by this method failed. Make sure to check the initialisation"
                        + " triggered by this method.");
    }

    @Test
    void staticAttributesComputedThroughAnotherClassKeepTheStudentsValue() {
        MockTest.W<Object> wrapper1 = fixture("Top");
        MockTest.W<Object> wrapper2 = fixture("Middle");
        MockTest.W<Object> source = fixture("Source");
        source.mockStatic().returning(method(source, "clean", String.class, String.class), "MOCK");

        assertThat(Top.TOP).isEqualTo("B");
        Reference.reachabilityFence(wrapper1); // the registry holds wrappers only weakly
        Reference.reachabilityFence(wrapper2); // the registry holds wrappers only weakly
    }

    @Test
    void mockStaticInitialisesNoOtherWrappedClass() {
        MockTest.W<Object> wrapper1 = fixture("Input");
        InputStream in = System.in;
        try {
            System.setIn(new ByteArrayInputStream("of an earlier test".getBytes(StandardCharsets.UTF_8)));
            fixture("Source").mockStatic();
            System.setIn(new ByteArrayInputStream("of this test".getBytes(StandardCharsets.UTF_8)));

            assertThat(Input.IN.nextLine()).isEqualTo("of this test");
        }
        finally {
            System.setIn(in);
        }
        Reference.reachabilityFence(wrapper1); // the registry holds wrappers only weakly
    }

    @Test
    void aClassThatUsesTheMockedClassOnlyInAMethodKeepsTheInputOfItsTest() {
        MockTest.W<Object> wrapper1 = fixture("InputUser");
        InputStream in = System.in;
        try {
            System.setIn(new ByteArrayInputStream("of an earlier test".getBytes(StandardCharsets.UTF_8)));
            fixture("Source").mockStatic();
            System.setIn(new ByteArrayInputStream("of this test".getBytes(StandardCharsets.UTF_8)));

            assertThat(InputUser.read()).isEqualTo("of this test");
        }
        finally {
            System.setIn(in);
        }
        Reference.reachabilityFence(wrapper1); // the registry holds wrappers only weakly
    }

    @Test
    void staticAttributesThatGetTheirValueThroughANestedClassKeepTheStudentsValue() {
        MockTest.W<Object> wrapper1 = fixture("Nesting");
        MockTest.W<Object> source = fixture("Source");
        source.mockStatic().returning(method(source, "clean", String.class, String.class), "MOCK");

        assertThat(Nesting.V).isEqualTo("n");
        Reference.reachabilityFence(wrapper1); // the registry holds wrappers only weakly
    }

    @Test
    void callsOfStaticInitialisersRunTheStudentsCodeAndAreNotRecorded() {
        MockTest.W<Object> text = fixture("Source");
        MethodWrapper<Object, String> clean = method(text, "clean", String.class, String.class);
        StaticMock<Object> mock = text.mockStatic().returning(clean, "MOCK");

        assertThat(Initialisers.Field.V).isEqualTo("a");
        assertThat(Initialisers.Constant.A.value).isEqualTo("a");
        assertThat(Initialisers.Data.V.a()).isEqualTo("a");
        assertThat(Initialisers.Singleton.INSTANCE.value).isEqualTo("a");
        assertThat(Initialisers.Lambda.V).isEqualTo("a");
        assertThat(Initialisers.Reference.V).isEqualTo("a");
        assertThat(Initialisers.Constants.V).isEqualTo("a");
        assertThat(Initialisers.Child.own).isEqualTo("a");
        assertThat(Initialisers.Child.inherited()).isEqualTo("a");
        assertThat(Initialisers.Nested.V).isEqualTo("a");
        assertThat(Initialisers.Local.V).isEqualTo("a");
        assertThat(Initialisers.Anonymous.V).isEqualTo("a");
        assertThat(Initialisers.Holder.get()).isEqualTo("a");
        assertThat(Initialisers.ThroughHelpers.V).isEqualTo("a");
        mock.assertNotCalled(clean);

        assertThat(Source.clean(" b ")).isEqualTo("MOCK");
        mock.assertCalled(clean, 1);
    }

    @Test
    void theStackIsOnlySearchedWhileCallsAreKept() throws Exception {
        MockTest.W<Object> text = fixture("Source");
        MethodWrapper<Object, String> clean = method(text, "clean", String.class, String.class);
        StaticMock<Object> mock = text.mockStatic().returning(clean, "MOCK");
        for (int i = 1; i < Mock.MAX_RECORDED_CALLS; i++) {
            Source.clean("x");
        }

        assertThat(initialisedAnew()).isEqualTo("a"); // one call is still to be kept
        mock.assertCalled(clean, Mock.MAX_RECORDED_CALLS - 1);
        Source.clean("x");
        assertThat(initialisedAnew()).isEqualTo("MOCK");
        mock.assertCalled(clean, Mock.MAX_RECORDED_CALLS + 1);
    }

    /** @return the attribute of {@link Initialisers.Fresh}, initialised by a class loader of its own */
    private static Object initialisedAnew() throws Exception {
        String name = Initialisers.Fresh.class.getName();
        byte[] code;
        try (InputStream in = Initialisers.class.getResourceAsStream("Initialisers$Fresh.class")) {
            code = in.readAllBytes();
        }
        Class<?> fresh = new ClassLoader(Initialisers.class.getClassLoader()) {
            Class<?> define() { return defineClass(name, code, 0, code.length); }
        }.define();
        return fresh.getField("V").get(null);
    }

    @Test
    void aMockedClassWhoseInitialiserRecursesKeepsItsHintAtLaterUses() {
        MockTest.W<Object> recursing = fixture("RecursingWhenMocked");
        MethodWrapper<Object, Integer> one = method(recursing, "one", int.class);
        assertThatThrownBy(recursing::mockStatic).isInstanceOf(AssertionError.class);

        assertThatThrownBy(() -> one.invoke()).isInstanceOf(AssertionError.class).satisfies(e -> {
            assertThat(Failure.isResourceError(e)).isTrue();
            assertThat(e.getMessage()).contains("Actual:   StackOverflowError")
                    .contains(Messages.FAILURE_STACK_OVERFLOW_HINT.get());
        });
    }

    @Test
    void endlessRecursionOfAnInitialiserKeepsItsHint() {
        MockTest.W<Object> recursing = fixture("Recursing");
        MethodWrapper<Object, Integer> one = method(recursing, "one", int.class);

        fixture("Source").mockStatic();

        assertThatThrownBy(() -> one.invoke()).isInstanceOf(AssertionError.class).satisfies(e -> {
            assertThat(Failure.isResourceError(e)).isTrue();
            assertThat(e.getMessage()).contains("Actual:   StackOverflowError")
                    .contains(Messages.FAILURE_STACK_OVERFLOW_HINT.get());
        });
    }

    @Test
    void arraysDeeperThanTheCopiedOnesAreNotCounted() {
        MockTest.W<Object> other = fixture("OtherTypes");
        MethodWrapper<Object, Void> take = method(other, "take", void.class, Object[].class);
        StaticMock<Object> mock = other.mockStatic();

        OtherTypes.take(new Object[] {new Object[] {new Object[] {new int[10_000_001]}}});

        assertThat(mock.calls(take)).hasSize(1);
    }

    @Test
    void generatedMethodsOfAnEnumAreNeitherReplacedNorRecorded() {
        MockTest.W<Object> level = fixture("Level");
        MethodWrapper<Object, Object> values = method(level, "values", (Class) Level[].class);
        MethodWrapper<Object, Object> valueOf = method(level, "valueOf", (Class) Level.class, String.class);
        MethodWrapper<Object, String> nameOf = method(level, "valueOf", String.class, int.class);
        MethodWrapper<Object, String> valuesAt = method(level, "values", String.class, int.class);
        MethodWrapper<Object, Object> shifted =
                method(level, "valueOf", (Class) Level.class, String.class, int.class);
        MethodWrapper<Object, Object> top = method(level, "top", (Class) Level.class);
        StaticMock<Object> mock = level.mockStatic().othersReturnDefaults();

        assertThat(Level.valueOf("LOW", 1)).isNull();
        assertThat(Level.top()).isNull();
        mock.assertCalled(shifted, 1);
        mock.assertCalled(top, 1);
        assertThat(Level.values()).containsExactly(Level.LOW, Level.HIGH);
        assertThat(Level.valueOf("HIGH")).isEqualTo(Level.HIGH);
        assertThat(Level.describe(Level.HIGH)).isNull();
        assertThat(Level.valueOf(1)).isNull();
        assertThat(Level.values(1)).isNull();
        mock.assertCalled(nameOf, 1);
        mock.assertCalled(valuesAt, 1);
        for (MethodWrapper<Object, Object> generated : List.of(values, valueOf)) {
            assertThatThrownBy(() -> mock.assertNotCalled(generated))
                    .isExactlyInstanceOf(IllegalArgumentException.class)
                    .hasMessage(generated.actualToString() + " of " + Level.class.getName()
                            + " is generated by the compiler: a static mock can neither replace nor record it.");
        }
    }

    @Test
    void valuesOfAnOrdinaryClassCanBeReplaced() {
        MockTest.W<Object> other = fixture("OtherTypes");
        other.mockStatic().returning(method(other, "values", int.class), 5);

        assertThat(OtherTypes.values()).isEqualTo(5);
    }

    private static String notKept(String signature, String owner) {
        return "The arguments of the calls of " + signature + " in class " + owner + " are not available: the arrays"
                + " passed to it have more than 10000000 elements altogether. Only the number of calls can be checked.";
    }

    @Test
    void largeArgumentsAreCountedButNotKeptBeyondTheLimit() {
        StaticMock<Object> mock = tools.mockStatic();
        int[] million = new int[1_000_000];
        for (int i = 0; i < 10; i++) {
            Tools.sum(million);
        }
        assertThat(mock.calls(sum)).hasSize(10);

        Tools.sum(new int[1]);
        assertThatThrownBy(() -> Tools.sum(null)).isInstanceOf(NullPointerException.class);

        mock.assertCalled(sum, 12);
        assertThatThrownBy(() -> mock.calls(sum)).isInstanceOf(AssertionError.class)
                .hasMessage(notKept("public static int sum(int[])", "StaticFixtures$Tools"));
        assertThatThrownBy(() -> mock.assertCalled(sum, 1)).isInstanceOf(AssertionError.class)
                .satisfies(e -> assertThat(e.getMessage()).endsWith(", … (+2)"));
        mock.resetCalls();
        Tools.sum(million);
        assertThat(mock.calls(sum)).hasSize(1);
    }

    @Test
    void noCallIsKeptAfterOneThatWasNot() {
        StaticMock<Object> mock = tools.mockStatic();
        Tools.sum(new int[6_000_000]);
        Tools.sum(new int[5_000_000]);
        Tools.sum(new int[1]); // would fit

        assertThatThrownBy(() -> mock.assertCalled(sum, 0))
                .satisfies(e -> assertThat(e.getMessage()).endsWith(", … (+2)"));
    }

    @Test
    void aFirstCallThatIsNotKeptLeavesNoListOfCalls() {
        StaticMock<Object> mock = tools.mockStatic();
        Tools.sum(new int[10_000_001]);

        assertThatThrownBy(() -> mock.assertCalled(sum, 0)).hasMessage("public static int sum(int[]) in class"
                + " StaticFixtures$Tools should be called 0 time(s), but was called 1 time(s).");
    }

    @Test
    void theLimitIsPerMethodAndCountsNestedArrays() {
        MockTest.W<Object> other = fixture("OtherTypes");
        MethodWrapper<Object, Integer> length = method(other, "length", int.class, int[].class);
        MethodWrapper<Object, Void> grid = method(other, "grid", void.class, int[][].class);
        StaticMock<Object> mock = other.mockStatic();

        OtherTypes.length(new int[10_000_000]); // uses all of this method's share
        OtherTypes.length(new int[1]);
        OtherTypes.grid(new int[4][1_000_000]);

        assertThatThrownBy(() -> mock.calls(length))
                .hasMessage(notKept("public static int length(int[])", "StaticFixtures$OtherTypes"));
        assertThat(mock.calls(grid)).hasSize(1);
        OtherTypes.grid(new int[7][1_000_000]);
        assertThatThrownBy(() -> mock.calls(grid))
                .hasMessage(notKept("public static void grid(int[][])", "StaticFixtures$OtherTypes"));
        mock.resetCalls();
        OtherTypes.grid(new int[4][1_000_000]);
        assertThat(mock.calls(grid)).hasSize(1);
    }

    @Test
    void everyStaticMockEndsAlsoIfRestoringOneFails() {
        List<StaticMock<Object>> mocks = new ArrayList<>();
        List<Throwable> thrown = new ArrayList<>();
        for (String name : List.of("Tools", "ParentTools")) {
            int[] calls = {0};
            mocks.add(new StaticMock<>(fixture(name), () -> instrumentation(new ArrayList<>(), t -> {
                if (calls[0]++ > 0) {
                    Throwable failure = new UnmodifiableClassException("no");
                    thrown.add(failure);
                    throw failure;
                }
            })));
        }
        MockTest.W<Object> counter = fixture("ForgotStatic");
        Object before = counter.getObj();

        assertThatThrownBy(StaticStateReset::resetAll).isExactlyInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("mockStatic() cannot restore class")
                .satisfies(e -> assertThat(e.getCause()).isSameAs(thrown.get(0))); // the first failure
        assertThat(thrown).hasSize(2);

        assertEnded(() -> mocks.get(0).othersReturnDefaults(), Tools.class);
        assertEnded(() -> mocks.get(1).othersReturnDefaults(), ParentTools.class);
        assertThat(counter.getObj()).isNotSameAs(before);
    }

    @Test
    void aClassThatFailedToInitialiseBeforeIsReported() {
        assertThatThrownBy(() -> Class.forName(FIXTURES + "FailedBefore")).isInstanceOf(Error.class);
        MockTest.W<Object> failed = fixture("FailedBefore");

        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(failed::mockStatic).isInstanceOf(AssertionError.class)
                    .hasMessage("Class StaticFixtures$FailedBefore cannot be used because the initialisation of its"
                            + " static attributes fails. Error: NoClassDefFoundError: Could not initialize class "
                            + FIXTURES + "FailedBefore");
        }
    }

    @Test
    void anArrayThatContainsItselfCanBeRecorded() {
        MockTest.W<Object> other = fixture("OtherTypes");
        MethodWrapper<Object, Void> take = method(other, "take", void.class, Object[].class);
        StaticMock<Object> mock = other.mockStatic();
        Object[] self = new Object[1];
        self[0] = self;

        OtherTypes.take(self);

        assertThat(mock.calls(take)).hasSize(1);
    }

    @Test
    void closeRestoresTheMethodAndKeepsTheCalls() {
        StaticMock<Object> mock = tools.mockStatic().returning(normalise, "x");
        Tools.normalise(" A ");

        mock.close();

        assertThat(Tools.normalise(" A ")).isEqualTo("a");
        mock.assertCalled(normalise, 1);
        assertThat(mock.calls(normalise)).containsExactly(new Object[] {" A "});
        assertEnded(() -> mock.override(normalise, args -> "y"), Tools.class);
        assertEnded(() -> mock.returning(normalise, "y"), Tools.class);
        assertEnded(mock::othersReturnDefaults, Tools.class);
        mock.close();
    }

    @Test
    void anotherMockEndsTheFirst() {
        StaticMock<Object> first = tools.mockStatic().returning(normalise, "first");
        Tools.normalise("a");

        StaticMock<Object> second = tools.mockStatic();
        assertThat(Tools.normalise(" A ")).isEqualTo("a");
        second.returning(normalise, "second");
        first.close();

        assertThat(Tools.normalise("a")).isEqualTo("second");
        first.assertCalled(normalise, 1);
        second.assertCalled(normalise, 2);
        assertEnded(() -> first.returning(normalise, "again"), Tools.class);
    }

    @Test
    void resetEndsEveryStaticMock() {
        MockTest.W<Object> parent = fixture("ParentTools");
        MethodWrapper<Object, Integer> one = method(parent, "one", int.class);
        StaticMock<Object> first = tools.mockStatic().returning(normalise, "x");
        StaticMock<Object> second = parent.mockStatic().returning(one, 5);

        StaticStateReset.resetAll();

        assertThat(Tools.normalise("a")).isEqualTo("a");
        assertThat(ParentTools.one()).isEqualTo(1);
        assertEnded(() -> first.assertNotCalled(normalise), Tools.class);
        assertEnded(() -> first.callCount(normalise), Tools.class);
        assertEnded(() -> first.calls(normalise), Tools.class);
        assertEnded(() -> first.override(normalise, args -> "y"), Tools.class);
        assertEnded(first::othersReturnDefaults, Tools.class);
        assertEnded(() -> second.assertCalled(one, 0), ParentTools.class);
        first.resetCalls();
        first.close();
        assertEnded(() -> first.assertNotCalled(normalise), Tools.class); // closing does not revive it
    }

    @Test
    void caseGroupsStartWithoutAStaticMock() throws Throwable {
        List<String> results = new ArrayList<>();
        List<DynamicTest> tests = Failure.caseGroupTestFactory("testNormalise", mockIt -> {
            if ((boolean) mockIt) {
                tools.mockStatic().returning(normalise, "x");
            }
            results.add(Tools.normalise("a"));
        }, Failure.caseGroup("mocked", List.of(true)), Failure.caseGroup("original", List.of(false)));

        for (DynamicTest test : tests) {
            test.getExecutable().execute();
        }

        assertThat(results).containsExactly("x", "a");
    }

    @Test
    void endlessRecursionKeepsItsHint() {
        MethodWrapper<Object, Integer> endless = method(tools, "endless", int.class, int.class);
        StaticMock<Object> mock = tools.mockStatic();

        assertThatThrownBy(() -> endless.invoke(0)).isInstanceOf(AssertionError.class)
                .satisfies(e -> assertThat(Failure.isResourceError(e)).isTrue());

        assertThat(mock.callCount(endless)).isGreaterThan(100);
        mock.returning(endless, 3);
        assertThat(Tools.endless(0)).isEqualTo(3);
    }

    @Test
    void adviceOnlyAsksTheDispatcher() throws Throwable {
        tools.mockStatic().returning(sum, 9);

        assertThat(StaticMockTransformer.Interception.enter(Tools.class, "sum([I)", null, new Object[] {new int[0]}))
                .containsExactly(9);
        assertThat(StaticMockTransformer.Interception.enter(ParentTools.class, "one()", null, new Object[0]))
                .isNull();
        StaticMockTransformer.Interception.exit(null, 1);
    }

    @Test
    void dispatcherChoosesTheResult() {
        assertThat(StaticMockDispatch.exit(null, 1)).isEqualTo(1);
        assertThat(StaticMockDispatch.exit(new Object[0], 1)).isEqualTo(1);
        assertThat(StaticMockDispatch.exit(new Object[] {2}, 1)).isEqualTo(2);
        assertThat(StaticMockDispatch.exit(new Object[] {null}, 1)).isNull();
    }

    /** What the next call of {@code retransformClasses} of a fake {@link Instrumentation} does. */
    private interface Retransformation {
        void run(StaticMockTransformer transformer) throws Throwable;
    }

    private static Instrumentation instrumentation(List<Object> transformers, Retransformation retransformation) {
        return (Instrumentation) Proxy.newProxyInstance(StaticMockTest.class.getClassLoader(),
                new Class<?>[] {Instrumentation.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "addTransformer" -> transformers.add(args[0]);
                        case "removeTransformer" -> {
                            return transformers.remove(args[0]);
                        }
                        case "retransformClasses" ->
                                retransformation.run((StaticMockTransformer) transformers.stream().findFirst()
                                        .orElse(null));
                        default -> throw new UnsupportedOperationException(method.getName());
                    }
                    return null;
                });
    }

    @Test
    void failingRetransformationIsReported() {
        Retransformation brokenClassFile =
                t -> assertThat(t.transform(null, "x", Tools.class, null, new byte[8])).isNull();
        Retransformation unmodifiable = t -> {
            throw new UnmodifiableClassException("no");
        };
        for (Retransformation retransformation : List.of(brokenClassFile, unmodifiable)) {
            List<Object> transformers = new ArrayList<>();

            assertThatThrownBy(() -> StaticMockTransformer.install(Tools.class,
                    instrumentation(transformers, retransformation)))
                    .isExactlyInstanceOf(IllegalStateException.class)
                    .hasMessage("mockStatic() cannot change " + Tools.class)
                    .cause().isNotNull();
            assertThat(transformers).isEmpty();
        }

        List<Object> transformers = new ArrayList<>();
        boolean[] fail = {false};
        StaticMockTransformer installed = StaticMockTransformer.install(Tools.class,
                instrumentation(transformers, t -> {
                    if (fail[0]) {
                        throw new UnmodifiableClassException("no");
                    }
                }));
        assertThat(transformers).containsExactly(installed);
        assertThat(installed.transform(null, "x", ParentTools.class, null, new byte[8])).isNull();
        fail[0] = true;

        assertThatThrownBy(installed::uninstall).isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage("mockStatic() cannot restore " + Tools.class)
                .hasCauseInstanceOf(UnmodifiableClassException.class);
        assertThat(transformers).isEmpty();
    }

    @Test
    void missingAgentIsExplained() {
        for (Throwable problem : List.of(new IllegalStateException("no agent"), new NoClassDefFoundError("x"))) {
            assertThatThrownBy(() -> StaticMockTransformer.instrumentation(() -> {
                if (problem instanceof Error error) {
                    throw error;
                }
                throw (RuntimeException) problem;
            })).isExactlyInstanceOf(IllegalStateException.class)
                    .hasMessage("mockStatic() needs the Byte Buddy agent. Start the test JVM with"
                            + " -javaagent:<path of byte-buddy-agent.jar>, see"
                            + " https://levenshtein.valentin-herrmann.com/ares-setup/#agent-for-static-mocks")
                    .hasCause(problem);
        }
    }
}
