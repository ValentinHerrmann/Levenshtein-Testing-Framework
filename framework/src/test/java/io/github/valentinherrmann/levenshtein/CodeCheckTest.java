package io.github.valentinherrmann.levenshtein;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.instruction.LineNumber;
import java.lang.classfile.instruction.LocalVariable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The checks of loops, streams and recursion on class files of {@code javac}; {@link CodeCheckAjcTest} repeats them
 * with those of {@code ajc}.
 */
class CodeCheckTest {

    private static final String PKG = "io.github.valentinherrmann.levenshtein.fixtures";
    private static final Path SOURCE =
            Path.of("src/test/java/io/github/valentinherrmann/levenshtein/fixtures/CodeFixtures.java");

    private ClassLoader before;

    /** @return the class loader of the compiled fixtures */
    ClassLoader fixtures() {
        return CodeCheckTest.class.getClassLoader();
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
    }

    // -------------------------------------------------------------------------
    // Loops
    // -------------------------------------------------------------------------

    @Test
    void everyKindOfLoopIsFoundWithItsLine() throws Exception {
        for (String name : List.of("forLoop", "whileLoop", "doWhileLoop", "forEachList", "forEachArray", "endless",
                "tryFinallyInLoop", "guardedSwitchInLoop", "switchAsCondition", "loopInGuardedCase",
                "loopBeforeStringConcatenation")) {
            MethodWrapper<?, ?> method = method("CodeLoops", name);
            assertFails(method::assertNoLoops, "Method:   " + method.signature(),
                    "Expected: no loop (for, while, do-while)",
                    "Actual:   loop in CodeLoops." + method.signature() + ", line " + line("loop " + name));
        }
        assertFails(method("CodeLoops", "labelled")::assertNoLoops, "Method:   labelled(int)",
                "Expected: no loop (for, while, do-while)",
                "Actual:   loop in CodeLoops.labelled(int), line " + line("loop labelledOuter"),
                "          loop in CodeLoops.labelled(int), line " + line("loop labelledInner"));
    }

    /** Depending on the compiler, the loop starts with the first instruction of its header or of its body. */
    @Test
    void lineOfALoopIsInItsHeaderOrTheFirstStatementOfItsBody() throws Exception {
        for (String name : List.of("multiLineDoWhile", "multiLineHeader", "guardedSwitchFirstInLoop",
                "continueInSwitch")) {
            MethodWrapper<?, ?> method = method("CodeLoops", name);
            String loop = "Actual:   loop in CodeLoops." + method.signature() + ", line ";
            int start = line("loop " + name);
            assertThat(messageOf(method::assertNoLoops).lines().skip(2).toList()).as(name).hasSize(1).first()
                    .isIn(loop + start, loop + (start + 1));
        }
    }

    @Test
    void codeWithoutALoopPasses() throws Exception {
        List<String> names = Arrays.stream(load("CodeNoLoops").getDeclaredMethods())
                .filter(m -> !m.isSynthetic()).map(Method::getName).toList();

        assertThat(names).hasSize(18);
        for (String name : names) {
            assertThatCode(method("CodeNoLoops", name)::assertNoLoops).as(name).doesNotThrowAnyException();
        }
        assertThatCode(type("CodeNoLoops")::assertNoLoops).doesNotThrowAnyException();
        assertThatCode(type("CodeInheritedTask")::assertNoLoops).doesNotThrowAnyException();
    }

    @Test
    void loopThatEndsInTheFirstRoundIsNotFound() throws Exception {
        assertThatCode(method("CodeLoops", "endsInTheFirstRound")::assertNoLoops).doesNotThrowAnyException();
    }

    @Test
    void methodNamedLikeWovenCodeIsChecked() throws Exception {
        String expected = "loop in CodeLoops.ajc$hidden(int), line " + line("loop wovenName");

        assertThat(messageOf(method("CodeLoops", "callsWovenName")::assertNoLoops)).endsWith("Actual:   " + expected);
        assertThat(messageOf(method("CodeLoops", "callsLambdaName")::assertNoLoops))
                .endsWith("Actual:   loop in CodeLoops.lambda$own(int), line " + line("loop lambdaName"));
        assertThat(messageOf(type("CodeLoops")::assertNoLoops).lines().map(String::strip)).contains(expected);
    }

    @Test
    void loopIsFoundInEverythingAMethodReaches() throws Exception {
        assertReachedLoop("helper", "CodeReach.privateHelper(int)", "helper");
        assertReachedLoop("overload", "CodeReach.overload(int, String)", "overload");
        assertReachedLoop("otherClass", "CodeOther.run(int)", "otherClass");
        assertReachedLoop("superclass", "CodeReachBase.inherited(int)", "inherited");
        assertReachedLoop("overridden", "CodeReachBase.overridden(int)", "overridden");
        assertReachedLoop("implementation", "CodeLoopTask.work(int)", "work");
        assertReachedLoop("interfaceReference", "CodeLoopTask.work(int)", "work");
        assertReachedLoop("ownPrint", "CodePrinter.print(Object)", "print");
        assertReachedLoop("inheritedImplementation", "CodeWorkBase.inheritedWork(int)", "inheritedWork");
        assertReachedLoop("defaultMethod", "CodeTask.defaultWork(int)", "defaultWork");
        assertReachedLoop("constructor", "CodeUsed(int)", "constructor");
        assertReachedLoop("constructorReference", "CodeUsed(int)", "constructor");
        assertReachedLoop("fieldInitializer", "CodeInitialized()", "initializer");
        assertReachedLoop("lambda", "CodeReach (Lambda)", "lambda");
        assertReachedLoop("methodReference", "CodeReach.referenced(int)", "referenced");
        assertReachedLoop("anonymousClass", "CodeReach.compare(Integer, Integer)", "anonymous");
        assertReachedLoop("localClass", "CodeReach.Local.run(int)", "local");
    }

    private void assertReachedLoop(String method, String place, String marker) throws Exception {
        assertThat(messageOf(method("CodeReach", method)::assertNoLoops).lines().skip(2)).as(method)
                .containsExactly("Actual:   loop in " + place + ", line " + line("loop " + marker));
    }

    @Test
    void unreachedCodeIsNotReported() throws Exception {
        for (String name : List.of("noCall", "namedComparator", "sameNameInAnUnrelatedClass", "privateInASubclass",
                "constructorOfASubclass", "jdkType", "noTextNeeded", "staticMethodOfALocalClass")) {
            assertThatCode(method("CodeUnreached", name)::assertNoLoops).as(name).doesNotThrowAnyException();
        }
        assertThatCode(method("CodeFixtures$Steps", "run")::assertNoLoops).doesNotThrowAnyException();
    }

    @Test
    void allLoopsAreListedOnceInOrder() throws Exception {
        assertFails(method("CodeLoops", "several")::assertNoLoops, "Method:   several(int)",
                "Expected: no loop (for, while, do-while)",
                "Actual:   loop in CodeLoops.several(int), line " + line("loop several1"),
                "          loop in CodeLoops.several(int), line " + line("loop several2"),
                "          loop in CodeLoops.severalHelper(int), line " + line("loop severalHelper"));
        assertFails(method("CodeLoops", "twoLambdasInOneLine")::assertNoLoops, "Method:   twoLambdasInOneLine(int)",
                "Expected: no loop (for, while, do-while)",
                "Actual:   loop in CodeLoops (Lambda), line " + line("loop twoLambdasInOneLine"));
    }

    @Test
    void classCheckCoversNestedClassesInitializersAndLambdas() throws Exception {
        List<String> lines = messageOf(type("CodeNest")::assertNoLoops).lines().toList();

        assertThat(lines).startsWith("Class:    CodeNest", "Expected: no loop (for, while, do-while)");
        assertThat(lines.get(2)).startsWith("Actual:   loop in ");
        List<String> places = lines.stream().skip(2).map(l -> l.substring("Actual:   loop in ".length())).toList();
        // the compilers order the members of a class differently
        assertThat(places.subList(0, 3)).containsExactlyInAnyOrder(
                "CodeNest (static), line " + line("loop nestStatic"),
                "CodeNest(int), line " + line("loop nestConstructor"),
                "CodeNest (Lambda), line " + line("loop nestLambda"));
        assertThat(places.subList(3, places.size())).containsExactly(
                "CodeNest.compare(Integer, Integer), line " + line("loop nestAnonymous"),
                "CodeNest.Local.run(int[], Inner[]), line " + line("loop nestLocal"),
                "CodeNest.Inner.run(int), line " + line("loop nestInner"));
    }

    // -------------------------------------------------------------------------
    // Streams
    // -------------------------------------------------------------------------

    @Test
    void streamsAreFound() throws Exception {
        Map<String, String> calls = Map.ofEntries(Map.entry("list", "List.stream()"),
                Map.entry("array", "Arrays.stream()"), Map.entry("text", "String.chars()"),
                Map.entry("range", "IntStream.range()"), Map.entry("lines", "Files.lines()"),
                Map.entry("reader", "BufferedReader.lines()"), Map.entry("reference", "Collection.stream()"),
                Map.entry("parallel", "List.parallelStream()"), Map.entry("collector", "Collectors.toList()"),
                Map.entry("random", "Random.ints()"), Map.entry("parameter", "Stream.forEach()"),
                Map.entry("builder", "Stream.Builder.build()"));
        for (Map.Entry<String, String> call : calls.entrySet()) {
            MethodWrapper<?, ?> method = method("CodeStreams", call.getKey());
            assertFails(method::assertNoStreams, "Method:   " + method.signature(), "Expected: no streams",
                    "Actual:   stream in CodeStreams." + method.signature() + ", line "
                            + line("stream " + call.getKey()) + ": " + call.getValue());
            assertThatCode(method::assertUsesStreams).as(call.getKey()).doesNotThrowAnyException();
        }
    }

    @Test
    void classCheckFindsStreams() {
        List<String> lines = messageOf(type("CodeStreams")::assertNoStreams).lines().toList();

        assertThat(lines).startsWith("Class:    CodeStreams", "Expected: no streams").hasSize(2 + 13);
        assertThatCode(type("CodeNoStreams")::assertNoStreams).doesNotThrowAnyException();
    }

    @Test
    void mentioningAStreamIsNoUse() throws Exception {
        for (String name : List.of("mentioned", "collections", "otherStreams", "arrays")) {
            MethodWrapper<?, ?> method = method("CodeNoStreams", name);
            assertThatCode(method::assertNoStreams).as(name).doesNotThrowAnyException();
            assertFails(method::assertUsesStreams, "Method:   " + method.signature(),
                    "Expected: solution with streams, e.g. stream() or IntStream.range(...)",
                    "Actual:   no stream found, not in the called methods either");
        }
    }

    @Test
    void usesStreamsInAHelperOrLambda() throws Exception {
        assertThatCode(method("CodeStreams", "inAHelper")::assertUsesStreams).doesNotThrowAnyException();
        assertThatCode(method("CodeStreams", "inALambda")::assertUsesStreams).doesNotThrowAnyException();
        assertThat(messageOf(method("CodeStreams", "inALambda")::assertNoStreams)).endsWith(
                "Actual:   stream in CodeStreams (Lambda), line " + line("stream inALambda") + ": List.stream()");
    }

    // -------------------------------------------------------------------------
    // Recursion
    // -------------------------------------------------------------------------

    @Test
    void recursionIsFound() throws Exception {
        for (String name : List.of("direct", "overload", "even", "odd", "lambda", "reference", "composite",
                "overriddenReference", "defaultMethod", "secondClass", "anonymousClass", "recursiveHelper")) {
            assertThatCode(method("CodeRecursion", name)::assertRecursive).as(name).doesNotThrowAnyException();
        }
    }

    @Test
    void toStringRecursionIsFound() throws Exception {
        for (String name : List.of("toString", "fieldText", "resultText", "castText", "variableText", "builderText",
                "newText", "arrayText", "utilityText", "textReference", "rawText")) {
            assertThatCode(method("CodeNode", name)::assertRecursive).as(name).doesNotThrowAnyException();
        }
    }

    @Test
    void recursiveTextInAMethodOfTheJdkIsFound() throws Exception {
        for (String name : List.of("CodeFormatText", "CodeFormattedText", "CodePrintfText", "CodeDefaultText",
                "CodeInsertText", "CodeConditionalText", "CodeSwitchText", "CodeTreeText", "CodeChildrenText", "CodeLocalListText",
                "CodeStaticCallText", "CodeBoundedText", "CodeGridText")) {
            assertThatCode(method(name, "toString")::assertRecursive).as(name).doesNotThrowAnyException();
        }
    }

    @Test
    void recursiveEqualsAndHashCodeAreFound() throws Exception {
        for (String name : List.of("CodeLinkNode", "CodeObjectsNode")) {
            assertThatCode(method(name, "equals")::assertRecursive).as(name).doesNotThrowAnyException();
            assertThatCode(method(name, "hashCode")::assertRecursive).as(name).doesNotThrowAnyException();
        }
        assertThatCode(method("CodeObjectsHashNode", "hashCode")::assertRecursive).doesNotThrowAnyException();
    }

    @Test
    void recursionThroughAnInterfaceOfTheJdkIsFound() throws Exception {
        assertThatCode(method("CodeSupplier", "get")::assertRecursive).doesNotThrowAnyException();
        assertThatCode(method("CodeSupplier", "anonymousClass")::assertRecursive).doesNotThrowAnyException();
        assertThatCode(new MethodWrapper<>(type("CodeAppender"), "append", Appendable.class,
                new Class<?>[] {char.class})::assertRecursive).doesNotThrowAnyException();
    }

    @Test
    void listWithLoopsIsNotRecursive() throws Exception {
        for (String name : List.of("CodeGenericList", "CodeGenericList$Node", "CodeSortedList", "CodeObjectList",
                "CodeObjectList$Node", "CodeRawList", "CodeRawList$Node", "CodeOwnList")) {
            for (Method m : load(name).getDeclaredMethods()) {
                if (!m.isSynthetic()) {
                    assertThat(messageOf(method(name, m.getName())::assertRecursive)).as(name + "." + m.getName())
                            .endsWith("Actual:   no recursive call found, not in the called methods either");
                }
            }
        }
        assertThat(messageOf(method("CodeNode", "objectText")::assertRecursive)).contains("no recursive call found");
    }

    @Test
    void noRecursion() throws Exception {
        for (String name : List.of("loop", "size", "start", "forwarding", "otherText", "variables", "toString")) {
            MethodWrapper<?, ?> method = method("CodeNoRecursion", name);
            assertFails(method::assertRecursive, "Method:   " + method.signature(),
                    "Expected: recursive solution (a method calls itself, directly or through other methods)",
                    "Actual:   no recursive call found, not in the called methods either");
        }
    }

    @Test
    void unknownTextTypeDoesNotCauseALoopFinding() throws Exception {
        for (String name : List.of("object", "element")) {
            assertThatCode(method("CodeUnknownText", name)::assertNoLoops).as(name).doesNotThrowAnyException();
            assertThatCode(method("CodeUnknownText", name)::assertNoStreams).as(name).doesNotThrowAnyException();
        }
        assertThatCode(method("CodeNode", "textReference")::assertNoLoops).doesNotThrowAnyException();
        for (String name : List.of("variable", "severalLines", "newObject", "result", "cast")) {
            assertThat(messageOf(method("CodeLoopText", name)::assertNoLoops)).as(name)
                    .endsWith("Actual:   loop in CodeLoopText.toString(), line " + line("loop text"));
        }
    }

    @Test
    void unknownTextTypeCountsForARequiredStream() throws Exception {
        assertThatCode(method("CodeStreams", "inTheTextOfAnElement")::assertUsesStreams).doesNotThrowAnyException();
        for (String name : List.of("inTheTextOfAnObject", "inTheTextOfAList")) {
            assertThat(messageOf(method("CodeStreams", name)::assertUsesStreams)).as(name)
                    .contains("no stream found");
        }
    }

    // -------------------------------------------------------------------------
    // Other cases
    // -------------------------------------------------------------------------

    @Test
    void methodWithoutCodeFails() throws Exception {
        String loops = "Expected: no loop (for, while, do-while)";
        MethodWrapper<?, ?> area = method("CodeAbstract", "area");
        String actual = "Actual:   Method area in class CodeAbstract is abstract (it has no implementation).";
        assertFails(area::assertNoLoops, "Method:   area(int)", loops, actual);
        assertFails(area::assertNoStreams, "Method:   area(int)", "Expected: no streams", actual);
        assertFails(area::assertUsesStreams, "Method:   area(int)",
                "Expected: solution with streams, e.g. stream() or IntStream.range(...)", actual);
        assertFails(area::assertRecursive, "Method:   area(int)",
                "Expected: recursive solution (a method calls itself, directly or through other methods)", actual);
        assertFails(method("CodeAbstract", "nativeArea")::assertNoLoops, "Method:   nativeArea(int)", loops,
                "Actual:   Method nativeArea in class CodeAbstract is abstract (it has no implementation).");
        assertFails(method("CodeTask", "work")::assertNoLoops, "Method:   work(int)", loops,
                "Actual:   Method work in class CodeTask is abstract (it has no implementation).");
        assertThatCode(type("CodeAbstract")::assertNoLoops).doesNotThrowAnyException();
    }

    @Test
    void missingClassOrMethodFailsAsUsual() {
        TestClassWrapper<Object> missing = type("CodeUnknownClassName");
        MethodWrapper<Object, Integer> method =
                new MethodWrapper<>(type("CodeLoops"), "somethingElse", int.class, "static");

        for (ThrowingCallable check : List.<ThrowingCallable>of(missing::assertNoLoops, missing::assertNoStreams)) {
            assertThat(messageOf(check))
                    .contains("Class CodeUnknownClassName in package " + PKG + " is not implemented as expected.");
        }
        for (ThrowingCallable check : List.<ThrowingCallable>of(method::assertNoLoops, method::assertNoStreams,
                method::assertUsesStreams, method::assertRecursive)) {
            assertThat(messageOf(check))
                    .contains("Method static int somethingElse() in class CodeLoops is not implemented as expected.");
        }
    }

    @Test
    void deviatingMethodIsChecked() throws Exception {
        MethodWrapper<Object, Integer> method =
                new MethodWrapper<>(type("CodeLoops"), "forLop", int.class, new Class<?>[] {int.class}, "static");

        assertFails(method::assertNoLoops, "Method:   forLoop(int)", "Expected: no loop (for, while, do-while)",
                "Actual:   loop in CodeLoops.forLoop(int), line " + line("loop forLoop"));
    }

    @Test
    void studentCodeDoesNotRun() throws Exception {
        String line = "loop in CodeStaticInitializer.count(int), line " + line("loop count");

        assertThat(messageOf(method("CodeStaticInitializer", "count")::assertNoLoops)).endsWith("Actual:   " + line);
        assertThat(messageOf(type("CodeStaticInitializer")::assertNoLoops)).contains(line,
                "loop in CodeStaticInitializer (static), line " + line("loop staticInitializer"));
        assertThat(System.getProperty("levenshtein.code.ran")).isNull();
    }

    @Test
    void germanTexts() throws Exception {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.DEUTSCH);

        assertFails(method("CodeLoops", "forLoop")::assertNoLoops, "Methode:     forLoop(int)",
                "Erwartet:    keine Schleife (for, while, do-while)",
                "Tatsächlich: Schleife in CodeLoops.forLoop(int), Zeile " + line("loop forLoop"));
        assertFails(type("CodeStreamText")::assertNoStreams, "Klasse:      CodeStreamText",
                "Erwartet:    keine Streams",
                "Tatsächlich: Stream in CodeStreamText.toString(), Zeile " + (line("class CodeStreamText") + 3)
                        + ": IntStream.range()");
        assertFails(method("CodeLoops", "forLoop")::assertUsesStreams, "Methode:     forLoop(int)",
                "Erwartet:    Lösung mit Streams, z. B. stream() oder IntStream.range(...)",
                "Tatsächlich: kein Stream gefunden, auch nicht in den aufgerufenen Methoden");
        assertFails(method("CodeLoops", "forLoop")::assertRecursive, "Methode:     forLoop(int)",
                "Erwartet:    rekursive Lösung (eine Methode ruft sich selbst auf, direkt oder über andere Methoden)",
                "Tatsächlich: kein rekursiver Aufruf gefunden, auch nicht in den aufgerufenen Methoden");
    }

    @Test
    void placeWithoutLineNumber() {
        assertThat(CodeCheck.place("Calculator.sum(int[])", 0)).isEqualTo("Calculator.sum(int[])");
        assertThat(CodeCheck.place("Calculator.sum(int[])", 1)).isEqualTo("Calculator.sum(int[]), line 1");
    }

    @Test
    void classFileWithoutDebugInformation(@TempDir Path folder) throws Exception {
        ClassTransform dropDebug = ClassTransform.transformingMethodBodies((builder, element) -> {
            if (!(element instanceof LineNumber || element instanceof LocalVariable)) {
                builder.with(element);
            }
        });
        for (String name : List.of("CodeOther", "CodeLoopText", "CodeTextSource", "CodeVariables")) {
            String file = (PKG + "." + name).replace('.', '/') + ".class";
            try (InputStream in = fixtures().getResourceAsStream(file)) {
                Path copy = folder.resolve(file);
                Files.createDirectories(copy.getParent());
                Files.write(copy, ClassFile.of().transformClass(ClassFile.of().parse(in.readAllBytes()), dropDebug));
            }
        }
        try (URLClassLoader loader = new URLClassLoader(new URL[] {folder.toUri().toURL()},
                ClassLoader.getPlatformClassLoader())) {
            Thread.currentThread().setContextClassLoader(loader);
            assertThat(messageOf(method("CodeOther", "run")::assertNoLoops))
                    .endsWith("Actual:   loop in CodeOther.run(int)");
            // the type of the variable is not known
            assertThatCode(method("CodeLoopText", "variable")::assertNoLoops).doesNotThrowAnyException();
            assertThatCode(method("CodeVariables", "toString")::assertRecursive).doesNotThrowAnyException();
            assertThatCode(method("CodeVariables", "element")::assertRecursive).doesNotThrowAnyException();
            assertThat(messageOf(method("CodeVariables", "length")::assertRecursive))
                    .contains("no recursive call found");
        }
    }

    @Test
    void constructorIsShownWithoutTheParametersOfTheCompiler() throws Exception {
        assertThat(messageOf(type("CodeEnumWithLoop")::assertNoLoops))
                .endsWith("Actual:   loop in CodeEnumWithLoop(int), line " + line("loop enumConstructor")
                        + "\n          loop in CodeEnumWithLoop.run(int, int), line " + line("loop enumMethod"));
        assertThat(messageOf(type("CodeOuter")::assertNoLoops).lines().skip(2).map(l -> l.substring(10)))
                .containsExactlyInAnyOrder(
                        "loop in CodeOuter.Inner(int), line " + line("loop innerConstructor"),
                        "loop in CodeOuter.Local(int), line " + line("loop localConstructor"),
                        "loop in CodeOuter.Nested(CodeOuter, Inner, int), line " + line("loop nestedConstructor"));
    }

    @Test
    void membersAreEqualByClassNameAndTypes() throws Exception {
        CodeCheck.Member direct = member("CodeRecursion", "direct");

        assertThat(direct).isEqualTo(member("CodeRecursion", "direct"))
                .hasSameHashCodeAs(member("CodeRecursion", "direct"))
                .isNotEqualTo(member("CodeRecursion", "even"))
                .isNotEqualTo(member("CodePartner", "back"))
                .isNotEqualTo("direct");
    }

    @Test
    void generatedMethodThatIsNoLambdaKeepsItsName() throws Exception {
        Class<?> c = load("CodeLoopComparator");
        ClassModel model = StudentCode.of(c).model(c);

        assertThat(new CodeCheck.Member(model,
                StudentCode.method(model, "compare", "(Ljava/lang/Object;Ljava/lang/Object;)I")).name())
                .isEqualTo("CodeLoopComparator.compare(Object, Object)");
    }

    // -------------------------------------------------------------------------

    private static CodeCheck.Member member(String className, String name) throws ClassNotFoundException {
        Class<?> c = load(className);
        ClassModel model = StudentCode.of(c).model(c);
        return new CodeCheck.Member(model, model.methods().stream()
                .filter(m -> m.methodName().equalsString(name)).findFirst().orElseThrow());
    }

    private static TestClassWrapper<Object> type(String name) {
        return new TestClassWrapper<>(name, PKG);
    }

    private static Class<?> load(String name) throws ClassNotFoundException {
        return Class.forName(PKG + "." + name, false, Thread.currentThread().getContextClassLoader());
    }

    /** @return the wrapper of the first (non-private) method with this name, with exactly its types */
    private static MethodWrapper<Object, Object> method(String className, String name) throws ClassNotFoundException {
        Method method = Arrays.stream(load(className).getDeclaredMethods())
                .filter(m -> m.getName().equals(name) && !m.isSynthetic())
                .filter(m -> !Modifier.isPrivate(m.getModifiers())).findFirst().orElseThrow();
        @SuppressWarnings("unchecked")
        Class<Object> returnType = (Class<Object>) method.getReturnType();
        return new MethodWrapper<>(type(className), name, returnType, method.getParameterTypes());
    }

    private static int line(String marker) throws IOException {
        List<String> lines = Files.readAllLines(SOURCE);
        List<Integer> found = IntStream.range(0, lines.size())
                .filter(i -> lines.get(i).endsWith("// " + marker) || lines.get(i).startsWith(marker + " "))
                .mapToObj(i -> i + 1).toList();
        assertThat(found).as(marker).hasSize(1);
        return found.getFirst();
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
