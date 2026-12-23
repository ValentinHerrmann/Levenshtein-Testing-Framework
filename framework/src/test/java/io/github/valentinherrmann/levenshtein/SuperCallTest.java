package io.github.valentinherrmann.levenshtein;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeBuilder;
import java.lang.classfile.Label;
import java.lang.classfile.MethodModel;
import java.lang.classfile.instruction.DiscontinuedInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The checks of what a constructor passes to {@code super(...)} on class files of {@code javac};
 * {@link SuperCallAjcTest} repeats them with those of {@code ajc}.
 */
class SuperCallTest {

    private static final String PKG = "io.github.valentinherrmann.levenshtein.fixtures";
    private static final Path SOURCE =
            Path.of("src/test/java/io/github/valentinherrmann/levenshtein/fixtures/SuperFixtures.java");
    private static final String RUN = "levenshtein.superCall.run";

    private static final ClassDesc OWN = ClassDesc.of("Own");
    private static final ClassDesc PARENT = ClassDesc.of("Parent");

    private ClassLoader before;

    /** @return the class loader of the compiled fixtures */
    ClassLoader fixtures() {
        return SuperCallTest.class.getClassLoader();
    }

    @BeforeEach
    void useFixtures() {
        before = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(fixtures());
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
    }

    @AfterEach
    void reset() {
        Thread.currentThread().setContextClassLoader(before);
        LevenshteinSettings.reset();
        System.clearProperty(RUN);
    }

    // -------------------------------------------------------------------------
    // One parameter
    // -------------------------------------------------------------------------

    @Test
    void unchangedParameterPasses() throws Exception {
        for (String name : List.of("Passed", "WithConstant", "LocalCopy", "Checked", "OnlyRead", "NotNull",
                "NotNullWithMessage", "NotNullWithSupplier", "MoreGeneralAndBack", "MoreGeneral", "ReadInLoop",
                "CopiesInLoop", "SameOnBothPaths", "ArrayChanged", "IgnoredFailure")) {
            assertBothPass(name, constructor(name), 0);
        }
        for (String name : List.of("Boxing", "Unboxing", "Implicit")) {
            Constructor<?>[] constructors = load(name).getDeclaredConstructors();
            assertThat(constructors).hasSizeGreaterThan(6);
            for (Constructor<?> c : constructors) {
                assertBothPass(c.toString(), constructor(name, c.getParameterTypes()), 0);
            }
        }
    }

    @Test
    void computedArgumentNeedsTheDerivedCheck() throws Exception {
        for (String name : List.of("Narrowed", "Cloned", "Trimmed", "PlusOne", "Joined", "Copied", "CopiedInLoop",
                "OwnHelper", "Corrected", "Conditional", "OnlyCompared", "OtherCondition",
                "AssignedUnderACondition", "Incremented", "CopyIncremented", "Parsed", "Patterns", "Wide",
                "WideDouble", "Element", "InstanceOf", "InNewArray", "InHelperArray", "ArraySize", "InSupplier",
                "UsedInCheckOnly", "InStaticField", "ParsedLong", "OtherUnboxing", "OtherNumber", "OwnValueOf",
                "OwnValueOfWithoutParameter", "OwnRequireNonNull", "WithDefault", "Reversed", "ComparedTo",
                "FieldOfParameter")) {
            assertStrictFails(name, "super(<computed>)");
        }
        for (String name : List.of("ParsedInSwitch", "LoopInSwitch")) {
            SuperCall call = analyse(name);
            assertThat(call.passes(false, 0)).as(name).isFalse();
            assertThat(call.passes(true, 0)).as(name).isTrue();
            assertThat(call.describe(i -> "text")).as(name).isEqualTo("super(\"a\", <computed>)");
        }

        assertFails(() -> constructor("Narrowed").assertPassesToSuper(0),
                "Constructor: SuperFixtures$Narrowed(long)",
                "Expected:    super(...) gets unchanged: number",
                "Actual:      super(<computed>), line " + line("Narrowed"));
    }

    @Test
    void constantOrMissingParameterFailsBoth() throws Exception {
        assertBothFail("Overwritten", "super(5)");
        assertBothFail("Five", "super(5)");
        assertBothFail("Null", "super(null)");
        assertBothFail("True", "super(true)");
        assertBothFail("False", "super(false)");
        assertBothFail("Letter", "super('x')");
        assertBothFail("BoxedLetter", "super('x')");
        assertBothFail("Text", "super(\"a\")");
        assertBothFail("Price", "super(1.50)");
        assertBothFail("Large", "super(5)");
        assertBothFail("ClassName", "super(String.class)");
        assertBothFail("NewArray", "super(<computed>)");
        assertBothFail("Constant", "super(DEFAULT)");
        assertBothFail("OtherStaticField", "super(DEFAULT)");
        assertBothFail("Nothing", "super()");
        assertBothFail("NotNullOnly", "super(<computed>)");
        assertBothFail("InOneBranch", "super(<computed>)");
        assertBothFail("AroundTry", "super(<computed>)");
        assertBothFail("UsedAfterwards", "super(<computed>)");
        assertBothFail("NewObjectOfTheSuperclass", "super(<computed>)");

        assertFails(() -> constructor("Overwritten").assertPassesDerivedToSuper(0),
                "Constructor: SuperFixtures$Overwritten(int)",
                "Expected:    super(...) gets (converted or copied is fine): number",
                "Actual:      super(5), line " + line("Overwritten"));
    }

    @Test
    void implicitCallOfTheSuperclassConstructorPassesNothing() throws Exception {
        for (String name : List.of("Implied", "NoSuperclass")) {
            for (String message : messages(constructor(name), 0)) {
                assertThat(message).as(name).containsPattern("Actual: {6}super\\(\\), line \\d+$");
            }
        }
    }

    @Test
    void constructorThatAlwaysThrowsPassesNothing() throws Exception {
        SuperCall call = analyse("AlwaysThrows");

        assertThat(call.passes(true, 0)).isFalse();
        assertThat(CodeCheck.place(call.describe(i -> "text"), call.line())).isEqualTo("super()");
    }

    @Test
    void sameConstantOnBothPathsStaysAConstant() throws Exception {
        assertBothFail("SameConstant", "super(1)");
        assertStrictFails("OtherConstant", "super(<computed>)");
    }

    @Test
    void newObjectOfTheSuperclassIsNotTheCall() throws Exception {
        ConstructorWrapper<Object> constructor = constructor("NewObjectAndParameter");

        assertBothPass("NewObjectAndParameter", constructor, 1);
        assertThat(messages(constructor, 0)).allSatisfy(m -> assertThat(m).contains("super(<computed>, number)"));
    }

    // -------------------------------------------------------------------------
    // Several parameters
    // -------------------------------------------------------------------------

    @Test
    void otherArgumentsAreNotChecked() throws Exception {
        ConstructorWrapper<Object> constructor = constructor("FurtherArguments");

        assertBothPass("FurtherArguments", constructor, 0);
        assertThat(messageOf(() -> constructor.assertPassesToSuper(0, 1)))
                .contains("gets unchanged: text, other\n", "super(text, 5, <computed>)");
        constructor.assertPassesDerivedToSuper(0, 1);
    }

    @Test
    void orderOfParametersWithTheSameType() throws Exception {
        assertFails(() -> constructor("Swapped").assertPassesToSuper(0, 1),
                "Constructor: SuperFixtures$Swapped(String, String)",
                "Expected:    super(...) gets unchanged: first, second",
                "Actual:      super(second, first), line " + line("Swapped"));
        assertThat(messages(constructor("Swapped"), 0, 1)).hasSize(2);
        assertBothPass("each alone", constructor("Swapped"), 0);
        assertBothPass("order of the call", constructor("Swapped"), 1, 0);
        assertBothPass("other types", constructor("OtherOrder"), 0, 1);
        assertBothPass("other type between", constructor("Around"), 0, 1, 0);
        assertBothPass("both orders", constructor("BothOrders"), 0, 1);
        assertBothPass("both orders", constructor("BothOrders"), 1, 0);
        assertThat(messages(constructor("SwappedAndComputed"), 0, 1)).hasSize(2);
    }

    @Test
    void parameterPassedTwice() throws Exception {
        assertBothPass("Square", constructor("Square"), 0);
        assertBothPass("Square", constructor("Square"), 0, 0);
        assertThat(messages(constructor("Square"), 0, 0, 0)).hasSize(2);
        assertBothPass("Half", constructor("Half"), 0);
        assertThat(messages(constructor("Half"), 0, 0))
                .allSatisfy(m -> assertThat(m).contains(": side, side\n", "super(side, 1)"));
        assertThat(messageOf(() -> constructor("SideAndDouble").assertPassesToSuper(0, 0)))
                .contains("super(side, <computed>)");
        constructor("SideAndDouble").assertPassesDerivedToSuper(0, 0);
    }

    @Test
    void longAndDoubleParametersKeepTheirPositions() throws Exception {
        ConstructorWrapper<Object> constructor = constructor("Numbers");

        assertBothPass("both", constructor, 1, 2);
        assertBothPass("text", constructor, 1);
        assertBothPass("last", constructor, 2);
        assertThat(messages(constructor, 0)).allSatisfy(m -> assertThat(m).contains(": first\n")
                .endsWith("super(last, text), line " + line("Numbers")));
    }

    // -------------------------------------------------------------------------
    // this(...)
    // -------------------------------------------------------------------------

    @Test
    void delegationWithThis() throws Exception {
        String name = "Delegating";
        ConstructorWrapper<Object> direct = constructor(name, String.class);
        assertBothPass("this(text, 5)", direct, 0);
        assertFails(() -> direct.assertPassesToSuper(0, 0), "Constructor: SuperFixtures$Delegating(String)",
                "Expected:    super(...) gets unchanged: text, text",
                "Actual:      super(text, 5), line " + line(name));

        ConstructorWrapper<Object> trimmed = constructor(name, String.class, char.class);
        trimmed.assertPassesDerivedToSuper(0);
        assertThat(messageOf(() -> trimmed.assertPassesToSuper(0)))
                .endsWith("super(<computed>, 5), line " + line("DelegatingTrimmed"));
        assertThat(messages(trimmed, 1)).hasSize(2);

        ConstructorWrapper<Object> twice = constructor(name, String.class, long.class);
        twice.assertPassesDerivedToSuper(0);
        assertThat(messageOf(() -> twice.assertPassesToSuper(0)))
                .endsWith("super(<computed>, 5), line " + line("DelegatingTwice"));

        assertBothPass("this(text, number)", constructor(name, int.class, String.class), 0, 1);
        ConstructorWrapper<Object> condition = constructor(name, String.class, boolean.class);
        condition.assertPassesDerivedToSuper(0);
        assertThat(messageOf(() -> condition.assertPassesToSuper(0))).contains("super(<computed>, 5)");

        ConstructorWrapper<Object> other = constructor(name, String.class, int.class, int.class);
        assertBothPass("this(text, second)", other, 0, 2);
        assertThat(messages(other, 1)).allSatisfy(m -> assertThat(m).contains(": first\n")
                .endsWith("super(text, second), line " + line("DelegatingToOther")));
    }

    @Test
    void useInTheConstructorThatIsCalledWithThis() throws Exception {
        String name = "DelegatingAndCorrecting";
        for (ConstructorWrapper<Object> c : List.of(constructor(name, String.class),
                constructor(name, int.class))) {
            c.assertPassesDerivedToSuper(0);
            assertThat(messageOf(() -> c.assertPassesToSuper(0))).contains("super(<computed>)");
        }
        constructor(name, int.class, String.class).assertPassesDerivedToSuper(0, 1);
    }

    @Test
    void orderThroughThis() throws Exception {
        String name = "DelegatingSwapped";
        assertBothPass("swapped twice", constructor(name, String.class, String.class, int.class), 0, 1);
        assertThat(messages(constructor(name, String.class, String.class, long.class), 0, 1)).allSatisfy(m ->
                assertThat(m).endsWith("super(second, first), line " + line(name)));
    }

    // -------------------------------------------------------------------------
    // Other elements
    // -------------------------------------------------------------------------

    @Test
    void innerClassSkipsTheOuterObject() throws Exception {
        ConstructorWrapper<Object> inner = wrapper("Inner", String.class, int.class);

        assertBothPass("Inner", inner, 0);
        assertThat(messages(inner, 1)).allSatisfy(m -> assertThat(m)
                .startsWith("Constructor: SuperFixtures$Inner(String, int)\n").contains(": number\n")
                .endsWith("super(text, 5), line " + line("Inner")));

        ConstructorWrapper<Object> both = wrapper("InnerOfInner", String.class, int.class);
        assertBothPass("InnerOfInner", both, 0);
        assertThat(messages(both, 1))
                .allSatisfy(m -> assertThat(m).endsWith("super(text), line " + line("InnerOfInner")));
    }

    @Test
    void brokenSuperclassConstructorDoesNotMatter() throws Exception {
        assertBothPass("BelowBroken", constructor("BelowBroken"), 0);

        assertThat(System.getProperty(RUN)).as("no student code ran").isNull();
    }

    @Test
    void deviatingTypesAreChecked() throws Exception {
        ConstructorWrapper<Object> constructor = wrapper("Deviating", int.class, String.class);

        assertBothPass("Deviating", constructor, 0, 1);
        assertThat(messageOf(() -> constructor.assertPassesToSuper(0, 0)))
                .startsWith("Constructor: SuperFixtures$Deviating(Integer, String)\n");
    }

    @Test
    void missingConstructorFailsAsUsual() {
        for (ConstructorWrapper<Object> c : List.of(wrapper("Passed", List.class),
                wrapper("NoClassWithSuchAName", int.class))) {
            assertThat(messages(c, 0)).allSatisfy(m -> assertThat(m).contains("is not implemented as expected"));
        }
    }

    @Test
    void wrongPositionsAreErrorsInTheTest() {
        ConstructorWrapper<Object> missing = wrapper("Missing", int.class, String.class);

        assertThatThrownBy(missing::assertPassesToSuper).isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessage("Name at least one parameter that is passed to super(...)");
        for (int index : new int[] {-1, 2}) {
            for (ThrowingCallable check : List.<ThrowingCallable>of(() -> missing.assertPassesToSuper(0, index),
                    () -> missing.assertPassesDerivedToSuper(index))) {
                assertThatThrownBy(check).isExactlyInstanceOf(IllegalArgumentException.class)
                        .hasMessage("There is no parameter " + index + " in the expected constructor "
                                + "SuperFixtures$Missing(int, String); positions start at 0");
            }
        }
    }

    @Test
    void germanTexts() throws Exception {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.DEUTSCH);

        assertFails(() -> constructor("Numbers").assertPassesToSuper(0, 1),
                "Konstruktor: SuperFixtures$Numbers(long, String, double)",
                "Erwartet:    super(...) erhält unverändert: first, text",
                "Tatsächlich: super(last, text), Zeile " + line("Numbers"));
        assertFails(() -> constructor("NewArray").assertPassesDerivedToSuper(0),
                "Konstruktor: SuperFixtures$NewArray(int[])",
                "Erwartet:    super(...) erhält (auch umgerechnet oder kopiert): values",
                "Tatsächlich: super(<berechnet>), Zeile " + line("NewArray"));
        assertThat(Messages.PARAMETER.format(2)).isEqualTo("Parameter 2");
    }

    // -------------------------------------------------------------------------
    // Code that compilers rarely or never write
    // -------------------------------------------------------------------------

    @Test
    void parameterWithoutName() throws Exception {
        MethodModel constructor = handmade(new ClassDesc[] {ConstantDescs.CD_long, ConstantDescs.CD_String},
                code -> code.aload(0).aload(3).invokespecial(PARENT, "<init>", to(ConstantDescs.CD_String)).return_());

        assertThat(analyse(constructor).describe(i -> SuperCall.parameterName(constructor, i, 0)))
                .isEqualTo("super(parameter 2)");
        assertThat(SuperCall.parameterName(constructor, 1, 1)).isEqualTo("parameter 1");
        assertThat(analyse(constructor).line()).isZero();
    }

    @Test
    void valuesMovedOnTheOperandStack() throws Exception {
        ClassDesc number = ConstantDescs.CD_int;
        ClassDesc wide = ConstantDescs.CD_long;
        ClassDesc[] two = {number, number};
        assertArguments(two, two, List.of(1, 0), code -> code.iload(1).iload(2).swap());
        assertArguments(two, new ClassDesc[] {number, number, number}, List.of(1, 0, 1),
                code -> code.iload(1).iload(2).dup_x1());
        assertArguments(two, new ClassDesc[] {number, number, number, number}, List.of(1, 0, 0, 1),
                code -> code.iload(1).iload(1).iload(2).dup_x2().pop().dup().pop().iload(2));
        assertArguments(two, new ClassDesc[] {number, number, number, number}, List.of(0, 1, 0, 1),
                code -> code.iload(1).iload(2).dup2());
        assertArguments(new ClassDesc[] {number, wide}, new ClassDesc[] {wide, number, wide}, List.of(1, 0, 1),
                code -> code.iload(1).lload(2).dup2_x1());
        assertArguments(new ClassDesc[] {wide, wide}, new ClassDesc[] {wide, wide, wide}, List.of(1, 0, 1),
                code -> code.lload(1).lload(3).dup2_x2());
        assertArguments(new ClassDesc[] {wide, number}, new ClassDesc[] {number, wide, number}, List.of(1, 0, 1),
                code -> code.lload(1).iload(3).dup_x2());
        assertArguments(new ClassDesc[] {wide, number}, new ClassDesc[] {number}, List.of(1),
                code -> code.iload(3).lload(1).pop2());
    }

    /** Instructions of old class files, and a value that no known instruction put on the operand stack. */
    @Test
    void unknownCodeIsNoError() throws Exception {
        assertThat(analyse(handmade(new ClassDesc[] {ConstantDescs.CD_int},
                code -> code.with(DiscontinuedInstruction.RetInstruction.of(1))))).satisfies(call -> {
            assertThat(call.args()).isEmpty();
            assertThat(call.passes(true, 0)).isFalse();
        });

        SuperCall subroutine = analyse(handmade(new ClassDesc[] {ConstantDescs.CD_int}, code -> {
            Label target = code.newLabel();
            code.with(DiscontinuedInstruction.JsrInstruction.of(target)).aload(0).iload(1)
                    .invokespecial(PARENT, "<init>", to(ConstantDescs.CD_int)).return_()
                    .labelBinding(target).astore(2).with(DiscontinuedInstruction.RetInstruction.of(2));
        }));
        assertThat(subroutine.passes(false, 0)).isTrue();

        SuperCall unknown = analyse(handmade(new ClassDesc[] {ConstantDescs.CD_int}, code ->
                code.astore(2).iload(1).pop().aload(2).invokespecial(PARENT, "<init>", to(ConstantDescs.CD_Object))
                        .return_()));
        assertThat(unknown.describe(i -> "number")).isEqualTo("super(<computed>)");
        SuperCall underACondition = analyse(handmade(new ClassDesc[] {ConstantDescs.CD_int}, code -> {
            Label skip = code.newLabel();
            code.iload(1).ifne(skip).istore(1).labelBinding(skip).aload(0).iload(1)
                    .invokespecial(PARENT, "<init>", to(ConstantDescs.CD_int)).return_();
        }));
        assertThat(underACondition.describe(i -> "number")).isEqualTo("super(<computed>)");
        SuperCall ofUnknownObject = analyse(handmade(new ClassDesc[] {ConstantDescs.CD_int}, code ->
                code.astore(2).aload(2).iload(1).invokespecial(PARENT, "<init>", to(ConstantDescs.CD_int)).return_()));
        assertThat(ofUnknownObject.passes(false, 0)).isTrue();
        SuperCall missing = analyse(handmade(new ClassDesc[] {ConstantDescs.CD_int},
                code -> code.invokespecial(PARENT, "<init>", to(ConstantDescs.CD_Object)).return_()));
        assertThat(missing.describe(i -> "number")).isEqualTo("super(<computed>)");
    }

    /** The compiler could write a loop without a condition as the first instruction of the constructor. */
    @Test
    void jumpBackToTheFirstInstruction() throws Exception {
        for (boolean increment : List.of(true, false)) {
            SuperCall call = analyse(handmade(new ClassDesc[] {ConstantDescs.CD_int, ConstantDescs.CD_int}, code -> {
                Label start = code.newBoundLabel();
                code.iload(1);
                if (increment) {
                    code.iinc(2, 1);
                }
                code.ifne(start).aload(0).iload(2).invokespecial(PARENT, "<init>", to(ConstantDescs.CD_int))
                        .return_();
            }));
            assertThat(call.passes(false, 1)).isEqualTo(!increment);
            assertThat(call.passes(true, 1)).isTrue();
        }
    }

    private static void assertArguments(ClassDesc[] parameters, ClassDesc[] passed, List<Integer> expected,
            Consumer<CodeBuilder> code) {
        SuperCall call = analyse(handmade(parameters, builder -> {
            builder.aload(0);
            code.accept(builder);
            builder.invokespecial(PARENT, "<init>", to(passed)).return_();
        }));
        assertThat(call.args()).extracting(SuperCall.Value::param).isEqualTo(expected);
        assertThat(call.used()).isEmpty();
    }

    private static MethodTypeDesc to(ClassDesc... types) {
        return MethodTypeDesc.of(ConstantDescs.CD_void, types);
    }

    /** @return the constructor of a class file of an old version, which needs no information about the stack */
    private static MethodModel handmade(ClassDesc[] parameters, Consumer<CodeBuilder> code) {
        ClassFile files = ClassFile.of(ClassFile.DeadCodeOption.KEEP_DEAD_CODE,
                ClassFile.StackMapsOption.DROP_STACK_MAPS);
        byte[] bytes = files.build(OWN, c -> c.withVersion(ClassFile.JAVA_5_VERSION, 0).withSuperclass(PARENT)
                .withMethodBody("<init>", to(parameters), 0, code));
        return files.parse(bytes).methods().getFirst();
    }

    /** The JVM refuses to load a few of the classes compiled by {@code ajc}, so only their class files are read. */
    private static SuperCall analyse(String name) throws ClassNotFoundException {
        StudentCode classes = StudentCode.of(load("Base"));
        ClassModel owner = classes.model(PKG.replace('.', '/') + "/SuperFixtures$" + name);
        MethodModel constructor = owner.methods().stream().filter(m -> m.methodName().equalsString("<init>"))
                .findFirst().orElseThrow();
        return SuperCall.of(classes, owner, constructor);
    }

    private static SuperCall analyse(MethodModel constructor) {
        ClassModel owner = constructor.parent().orElseThrow();
        return SuperCall.of(StudentCode.of(SuperCallTest.class), owner, constructor);
    }

    // -------------------------------------------------------------------------

    private static void assertBothPass(String name, ConstructorWrapper<Object> constructor, int... params) {
        assertThatCode(() -> constructor.assertPassesToSuper(params)).as(name).doesNotThrowAnyException();
        assertThatCode(() -> constructor.assertPassesDerivedToSuper(params)).as(name).doesNotThrowAnyException();
    }

    private static void assertStrictFails(String name, String actual) throws ClassNotFoundException {
        ConstructorWrapper<Object> constructor = constructor(name);
        assertThat(messageOf(() -> constructor.assertPassesToSuper(0))).as(name)
                .contains("Actual:      " + actual + ", line ");
        assertThatCode(() -> constructor.assertPassesDerivedToSuper(0)).as(name).doesNotThrowAnyException();
    }

    private static void assertBothFail(String name, String actual) throws Exception {
        for (String message : messages(constructor(name), 0)) {
            assertThat(message).as(name).endsWith("Actual:      " + actual + ", line " + line(name));
        }
    }

    /** @return the messages of both checks */
    private static List<String> messages(ConstructorWrapper<Object> constructor, int... params) {
        return List.of(messageOf(() -> constructor.assertPassesToSuper(params)),
                messageOf(() -> constructor.assertPassesDerivedToSuper(params)));
    }

    private static Class<?> load(String name) throws ClassNotFoundException {
        return Class.forName(PKG + ".SuperFixtures$" + name, false, Thread.currentThread().getContextClassLoader());
    }

    /** @return the wrapper of the only constructor */
    private static ConstructorWrapper<Object> constructor(String name) throws ClassNotFoundException {
        Constructor<?>[] constructors = load(name).getDeclaredConstructors();
        assertThat(constructors).as(name).hasSize(1);
        return wrapper(name, constructors[0].getParameterTypes());
    }

    private static ConstructorWrapper<Object> constructor(String name, Class<?>... types)
            throws ReflectiveOperationException {
        return wrapper(name, load(name).getDeclaredConstructor(types).getParameterTypes());
    }

    private static ConstructorWrapper<Object> wrapper(String name, Class<?>... types) {
        return new ConstructorWrapper<>(new TestClassWrapper<>("SuperFixtures$" + name, PKG), types);
    }

    private static int line(String marker) {
        try {
            List<String> lines = Files.readAllLines(SOURCE);
            List<Integer> found = IntStream.range(0, lines.size())
                    .filter(i -> lines.get(i).endsWith("// line " + marker)).mapToObj(i -> i + 1).toList();
            assertThat(found).as(marker).hasSize(1);
            return found.getFirst();
        }
        catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String messageOf(ThrowingCallable check) {
        Throwable[] thrown = new Throwable[1];
        assertThatThrownBy(check).isExactlyInstanceOf(AssertionError.class).satisfies(t -> thrown[0] = t);
        return thrown[0].getMessage();
    }

    private static void assertFails(ThrowingCallable check, String... block) {
        assertThat(messageOf(check)).isEqualTo(String.join("\n", block));
    }
}
