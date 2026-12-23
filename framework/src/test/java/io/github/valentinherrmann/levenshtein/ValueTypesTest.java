package io.github.valentinherrmann.levenshtein;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeBuilder;
import java.lang.classfile.CodeElement;
import java.lang.classfile.Instruction;
import java.lang.classfile.Label;
import java.lang.classfile.MethodModel;
import java.lang.classfile.TypeKind;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

/**
 * The types of the first argument of {@code Objects.equals}, which lies below the second one on the operand stack, in
 * class files of {@code javac}; {@link ValueTypesAjcTest} repeats the tests with those of {@code ajc}.
 */
class ValueTypesTest {

    private static final String OPERANDS = "io.github.valentinherrmann.levenshtein.fixtures.CodeOperands";
    private static final Set<ClassDesc> NODE = Set.of(ClassDesc.of(OPERANDS));

    private static final ClassDesc ANY = ClassDesc.of("Any");
    private static final ClassDesc FIRST = ClassDesc.of("First");
    private static final ClassDesc SECOND = ClassDesc.of("Second");

    /** @return the class loader of the checked classes: all test classes, because the fixtures lack 23 opcodes */
    ClassLoader fixtures() {
        return ValueTypesTest.class.getClassLoader();
    }

    @Test
    void valueBelowOtherValues() throws Exception {
        for (String name : List.of("IntField", "LongField", "LongStatic", "IntElement", "LongElement",
                "IntAssignment", "Numbers", "Arrays", "Conditions", "Switches", "SparseSwitch", "Lambda",
                "SwitchResult", "SparseSwitchResult", "NestedArguments")) {
            assertThat(firstArgument(name, "equals")).as(name).isEqualTo(NODE);
        }
    }

    @Test
    void genericValue() throws Exception {
        for (String name : List.of("ofList", "ofMethod", "ofBox", "ofNestedList", "ofStaticCall", "ofFirstVariable",
                "ofSecondVariable", "ofParameter")) {
            assertThat(firstArgument("Generics", name)).as(name).isEqualTo(NODE);
        }
        assertThat(firstArgument("Generics", "ofText")).isEmpty();
        assertThat(firstArgument("Generics", "ofComparable")).containsExactly(ValueTypes.OBJECT);
        for (String name : List.of("ofCast", "ofCastVariable")) {
            assertThat(firstArgument("Generics", name)).as(name)
                    .containsExactly(ClassDesc.of("java.util.function.Supplier"));
        }
    }

    @Test
    void unknownValue() throws Exception {
        assertThat(firstArgument("Generics", "ofRawList")).isNull();
        assertThat(firstArgument("Generics", "ofRawElement")).isNull();

        Code code = code("IntField", "equals");
        int first = IntStream.range(0, code.elements().size())
                .filter(i -> code.elements().get(i) instanceof Instruction).findFirst()
                .orElseThrow();
        assertThat(code.values().of(first, 0)).isNull();
    }

    @Test
    void variableArguments() throws Exception {
        Code hash = code("NestedArguments", "hashCode");

        assertThat(hash.values().ofArguments(hash.call("hash")))
                .containsExactly(Set.of(ClassDesc.of("java.lang.Integer")), Set.of(), NODE);
        Code equals = code("IntField", "equals");
        assertThat(equals.values().ofArguments(equals.call("equals"))).isEmpty();
    }

    @Test
    void nothingIsLeftOnTheOperandStackAtTheEnd() throws Exception {
        StudentCode classes = StudentCode.of(Class.forName(OPERANDS, false, fixtures()));
        int ends = 0;
        for (ClassModel model : classes.models()) {
            for (MethodModel method : model.methods()) {
                List<CodeElement> elements = method.code().map(c -> c.elementList()).orElse(List.of());
                ValueTypes values = new ValueTypes(classes, elements);
                for (int i = 0; i < elements.size(); i++) {
                    if (elements.get(i) instanceof ReturnInstruction end) {
                        ends++;
                        assertThat(values.of(i, end.typeKind() == TypeKind.VOID ? 0 : 1))
                                .as(model.thisClass().asInternalName() + "." + method.methodName()).isNull();
                    }
                }
            }
        }
        assertThat(ends).isGreaterThan(300);
    }

    @Test
    void codeAfterAJumpHasTheStackOfItsOwnPath() throws Exception {
        List<CodeElement> elements = handmade(code -> {
            Label other = code.newLabel();
            Label end = code.newLabel();
            code.getstatic(ANY, "first", FIRST).iconst_1().ifne(other)
                    .pop().getstatic(ANY, "second", SECOND).nop().goto_(end)
                    .labelBinding(other).areturn()
                    .labelBinding(end).areturn();
        });
        ValueTypes values = new ValueTypes(StudentCode.of(Class.forName(OPERANDS, false, fixtures())), elements);
        List<Integer> ends = returns(elements);

        assertThat(values.of(ends.get(0), 0)).containsExactly(FIRST);
        assertThat(values.of(ends.get(1), 0)).containsExactly(SECOND);
    }

    /** The values below the loop are not known in code that only a jump back reaches. */
    @Test
    void codeAfterALoopHasTheValuesBelowTheLoop() throws Exception {
        List<CodeElement> elements = handmade(code -> {
            Label body = code.newLabel();
            Label condition = code.newLabel();
            Label end = code.newLabel();
            code.getstatic(ANY, "first", FIRST).goto_(condition)
                    .labelBinding(body).getstatic(ANY, "second", SECOND).goto_(end)
                    .labelBinding(condition).iconst_1().ifne(body).getstatic(ANY, "any", ANY)
                    .labelBinding(end).areturn();
        });
        ValueTypes values = new ValueTypes(StudentCode.of(Class.forName(OPERANDS, false, fixtures())), elements);
        int end = returns(elements).getFirst();

        assertThat(values.of(end, 0)).containsExactlyInAnyOrder(SECOND, ANY);
        assertThat(values.of(end, 1)).containsExactly(FIRST);
    }

    /** The order of the variables in the class file does not matter. */
    @Test
    void variableWithTheSlotOfAnotherOne() throws Exception {
        for (boolean firstBefore : List.of(true, false)) {
            List<CodeElement> elements = handmade(code -> {
                Label start = code.newLabel();
                Label middle = code.newLabel();
                Label end = code.newLabel();
                code.aconst_null().astore(1).labelBinding(start).aload(1).ifnull(middle).aload(1).areturn()
                        .labelBinding(middle).aload(1).areturn().labelBinding(end);
                if (firstBefore) {
                    code.localVariable(1, "a", FIRST, start, middle).localVariable(1, "b", SECOND, middle, end);
                }
                else {
                    code.localVariable(1, "b", SECOND, middle, end).localVariable(1, "a", FIRST, start, middle);
                }
            });
            ValueTypes values =
                    new ValueTypes(StudentCode.of(Class.forName(OPERANDS, false, fixtures())), elements);
            List<Integer> ends = returns(elements);

            assertThat(values.of(ends.get(0), 0)).as("first before: " + firstBefore).containsExactly(FIRST);
            assertThat(values.of(ends.get(1), 0)).as("first before: " + firstBefore).containsExactly(SECOND);
        }
    }

    private static List<CodeElement> handmade(Consumer<CodeBuilder> code) {
        ClassFile files = ClassFile.of(ClassFile.StackMapsOption.DROP_STACK_MAPS);
        byte[] bytes = files.build(ANY, c -> c.withVersion(ClassFile.JAVA_5_VERSION, 0)
                .withMethodBody("run", MethodTypeDesc.of(ANY), ClassFile.ACC_STATIC, code));
        return files.parse(bytes).methods().getFirst().code().orElseThrow().elementList();
    }

    private static List<Integer> returns(List<CodeElement> elements) {
        return IntStream.range(0, elements.size()).filter(i -> elements.get(i) instanceof ReturnInstruction).boxed()
                .toList();
    }

    private Set<ClassDesc> firstArgument(String className, String method) throws ClassNotFoundException {
        Code code = code(className, method);
        return code.values().of(code.call("equals"), 1);
    }

    private Code code(String className, String method) throws ClassNotFoundException {
        Class<?> c = Class.forName(OPERANDS + "$" + className, false, fixtures());
        StudentCode classes = StudentCode.of(c);
        ClassModel model = classes.model(c);
        List<CodeElement> elements = model.methods().stream().filter(m -> m.methodName().equalsString(method))
                .findFirst().orElseThrow().code().orElseThrow().elementList();
        return new Code(elements, new ValueTypes(classes, elements));
    }

    private record Code(List<CodeElement> elements, ValueTypes values) {

        /** @return the position of the last call of this method of {@code Objects} */
        int call(String name) {
            return IntStream.range(0, elements.size()).boxed().sorted(Comparator.reverseOrder())
                    .filter(i -> elements.get(i) instanceof InvokeInstruction call
                            && call.owner().asInternalName().equals("java/util/Objects")
                            && call.name().equalsString(name))
                    .findFirst().orElseThrow();
        }
    }
}
