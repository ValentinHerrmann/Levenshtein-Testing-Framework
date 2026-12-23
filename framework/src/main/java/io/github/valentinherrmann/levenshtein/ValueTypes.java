package io.github.valentinherrmann.levenshtein;

import java.lang.classfile.Attributes;
import java.lang.classfile.CodeElement;
import java.lang.classfile.Instruction;
import java.lang.classfile.Label;
import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;
import java.lang.classfile.instruction.ArrayLoadInstruction;
import java.lang.classfile.instruction.ArrayStoreInstruction;
import java.lang.classfile.instruction.BranchInstruction;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.ConvertInstruction;
import java.lang.classfile.instruction.FieldInstruction;
import java.lang.classfile.instruction.IncrementInstruction;
import java.lang.classfile.instruction.InvokeDynamicInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.LabelTarget;
import java.lang.classfile.instruction.LoadInstruction;
import java.lang.classfile.instruction.LocalVariable;
import java.lang.classfile.instruction.LocalVariableType;
import java.lang.classfile.instruction.LookupSwitchInstruction;
import java.lang.classfile.instruction.NewMultiArrayInstruction;
import java.lang.classfile.instruction.NewObjectInstruction;
import java.lang.classfile.instruction.NewPrimitiveArrayInstruction;
import java.lang.classfile.instruction.NewReferenceArrayInstruction;
import java.lang.classfile.instruction.NopInstruction;
import java.lang.classfile.instruction.OperatorInstruction;
import java.lang.classfile.instruction.SwitchCase;
import java.lang.classfile.instruction.TableSwitchInstruction;
import java.lang.classfile.instruction.TypeCheckInstruction;
import java.lang.constant.ClassDesc;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The declared types of the values that one method of the student passes to its calls, as far as they can be seen in
 * the class file. It goes through the instructions once and notes for every value on the operand stack which
 * instructions may have pushed it.
 *
 * <p>The results are sets because the branches of a conditional expression may have different types. They contain
 * {@link #OBJECT} for a value of a type variable without a student class as bound, e.g. {@code T}, too. {@code null}
 * stands for a value of unknown type.</p>
 */
final class ValueTypes {

    static final ClassDesc OBJECT = ClassDesc.of("java.lang.Object");

    /** A class name or type variable among the type arguments, e.g. in {@code Ljava/util/Map<LNode;TT;>;}. */
    private static final Pattern TYPE_ARGUMENT = Pattern.compile("(?<=[<;*+\\-\\[])(?:L([^;<]+)|T[^;]+)");

    /**
     * A value on the operand stack.
     *
     * @param origins the positions of the instructions that may have pushed it
     * @param wide whether it is a {@code long} or {@code double}, which some stack instructions count twice
     */
    private record Value(Set<Integer> origins, boolean wide) {
    }

    private final StudentCode classes;
    private final List<CodeElement> code;
    private final Map<Label, Integer> labels = new HashMap<>();

    /** The operand stack before each instruction, the top is the last element. */
    private final Map<Integer, List<Value>> stacks = new HashMap<>();

    ValueTypes(StudentCode classes, List<CodeElement> code) {
        this.classes = classes;
        this.code = code;
        for (int i = 0; i < code.size(); i++) {
            if (code.get(i) instanceof LabelTarget target) {
                labels.put(target.label(), i);
            }
        }
        followStack();
    }

    /**
     * @param label a label of the code
     * @return its position in the code
     */
    int position(Label label) {
        return labels.get(label);
    }

    /**
     * @param position the position of an instruction
     * @param depth how many values lie above the wanted one on the operand stack before this instruction
     * @return the types that the value may have, {@code null} if they are not known
     */
    Set<ClassDesc> of(int position, int depth) {
        return union(origins(position, depth), this::typesOf);
    }

    /**
     * @param position the position of a call with a variable number of arguments
     * @return the types of each of these arguments, empty if an existing array is passed
     */
    List<Set<ClassDesc>> ofArguments(int position) {
        Set<Integer> arrays = origins(position, 0);
        return IntStream.range(0, position)
                .filter(i -> code.get(i) instanceof ArrayStoreInstruction && arrays.equals(origins(i, 2)))
                .mapToObj(i -> of(i, 0)).toList();
    }

    /**
     * @return the results for all origins, {@code null} if one of them is {@code null} or there is no origin
     */
    private static Set<ClassDesc> union(Set<Integer> origins, IntFunction<Set<ClassDesc>> lookup) {
        Set<ClassDesc> types = new LinkedHashSet<>();
        for (int origin : origins) {
            Set<ClassDesc> found = lookup.apply(origin);
            if (found == null) {
                return null;
            }
            types.addAll(found);
        }
        return origins.isEmpty() ? null : types;
    }

    // -------------------------------------------------------------------------
    // Operand stack
    // -------------------------------------------------------------------------

    /**
     * @param position the position of an instruction
     * @param depth how many values lie above the wanted one on the operand stack before this instruction
     * @return the positions of the instructions that may have pushed the value, empty if they are not known
     */
    Set<Integer> origins(int position, int depth) {
        List<Value> stack = stacks.get(position);
        return depth < stack.size() ? stack.get(stack.size() - 1 - depth).origins() : Set.of();
    }

    private void followStack() {
        Map<Label, List<Value>> atTargets = new HashMap<>();
        List<Value> stack = new ArrayList<>();
        for (int i = 0; i < code.size(); i++) {
            switch (code.get(i)) {
                case LabelTarget target -> stack = join(stack, atTargets.get(target.label()));
                case Instruction instruction -> {
                    stacks.put(i, List.copyOf(stack));
                    execute(instruction, i, stack);
                    for (Label target : targets(instruction)) {
                        atTargets.put(target, join(new ArrayList<>(stack), atTargets.get(target)));
                    }
                    if (endsPath(instruction)) { // the code after it is only reached by a jump
                        stack.clear();
                    }
                }
                default -> {
                }
            }
        }
    }

    /**
     * @return the stack where two paths meet; the lower values are missing in a path whose code is only reached by a
     *         jump back, and all of them in a path that ended before
     */
    private static List<Value> join(List<Value> stack, List<Value> other) {
        if (other == null) {
            return stack;
        }
        int missing = stack.size() - other.size();
        if (missing < 0) {
            return join(other, stack);
        }
        List<Value> joined = new ArrayList<>(stack);
        for (int i = 0; i < other.size(); i++) {
            Value value = stack.get(missing + i);
            Set<Integer> origins = new TreeSet<>(value.origins());
            origins.addAll(other.get(i).origins());
            joined.set(missing + i, new Value(origins, value.wide()));
        }
        return joined;
    }

    private static void execute(Instruction instruction, int position, List<Value> stack) {
        switch (instruction.opcode()) {
            case DUP -> copyTop(stack, 1, 0);
            case DUP_X1 -> copyTop(stack, 1, 1);
            case DUP_X2 -> copyTop(stack, 1, 2);
            case DUP2 -> copyTop(stack, 2, 0);
            case DUP2_X1 -> copyTop(stack, 2, 1);
            case DUP2_X2 -> copyTop(stack, 2, 2);
            case SWAP -> {
                copyTop(stack, 1, 1);
                top(stack, 1, 0).clear();
            }
            case POP -> top(stack, 1, 0).clear();
            case POP2 -> top(stack, 2, 0).clear();
            default -> {
                int size = stack.size();
                stack.subList(Math.max(size - pops(instruction), 0), size).clear();
                TypeKind pushed = pushed(instruction);
                if (pushed != TypeKind.VOID) {
                    stack.add(new Value(Set.of(position), pushed.slotSize() == 2));
                }
            }
        }
    }

    /**
     * Inserts a copy of the top values below the next ones.
     *
     * @param slots the size of the copied values
     * @param below the size of the values that they are inserted below
     */
    private static void copyTop(List<Value> stack, int slots, int below) {
        List<Value> top = List.copyOf(top(stack, slots, 0));
        int skipped = top(stack, below, top.size()).size();
        stack.addAll(stack.size() - top.size() - skipped, top);
    }

    /**
     * @param slots the size of the wanted values; a wide one has two slots
     * @param skip how many values lie above them
     * @return the part of the stack with these values
     */
    private static List<Value> top(List<Value> stack, int slots, int skip) {
        int end = Math.max(stack.size() - skip, 0);
        int start = end;
        for (int left = slots; left > 0 && start > 0; start--) {
            left -= stack.get(start - 1).wide() ? 2 : 1;
        }
        return stack.subList(start, end);
    }

    /**
     * @return the labels to which the instruction may jump
     */
    static List<Label> targets(Instruction instruction) {
        return switch (instruction) {
            case BranchInstruction branch -> List.of(branch.target());
            case TableSwitchInstruction table -> targets(table.defaultTarget(), table.cases());
            case LookupSwitchInstruction lookup -> targets(lookup.defaultTarget(), lookup.cases());
            default -> List.of();
        };
    }

    private static List<Label> targets(Label defaultTarget, List<SwitchCase> cases) {
        return Stream.concat(Stream.of(defaultTarget), cases.stream().map(SwitchCase::target)).toList();
    }

    /**
     * @return whether the next instruction in the code is only reached by a jump
     */
    static boolean endsPath(Instruction instruction) {
        return switch (instruction.opcode().kind()) {
            case RETURN, THROW_EXCEPTION, TABLE_SWITCH, LOOKUP_SWITCH -> true;
            case BRANCH -> isGoto(instruction);
            default -> false;
        };
    }

    private static boolean isGoto(Instruction instruction) {
        return instruction.opcode().name().startsWith("GOTO"); // or GOTO_W
    }

    /**
     * @return the kind of the value that the instruction leaves on the stack, {@link TypeKind#VOID} if it leaves none
     */
    private static TypeKind pushed(Instruction instruction) {
        return switch (instruction) {
            case LoadInstruction load -> load.typeKind();
            case ConstantInstruction constant -> constant.typeKind();
            case ArrayLoadInstruction load -> load.typeKind();
            case OperatorInstruction operator -> operator.typeKind();
            case ConvertInstruction conversion -> conversion.toType();
            case FieldInstruction field -> isPut(field) ? TypeKind.VOID : TypeKind.from(field.typeSymbol());
            case InvokeInstruction call -> TypeKind.from(call.typeSymbol().returnType());
            case InvokeDynamicInstruction call -> TypeKind.from(call.typeSymbol().returnType());
            case NewObjectInstruction _, NewPrimitiveArrayInstruction _, NewReferenceArrayInstruction _,
                 NewMultiArrayInstruction _, TypeCheckInstruction _ -> TypeKind.REFERENCE;
            default -> TypeKind.VOID;
        };
    }

    /**
     * @return how many values the instruction takes from the operand stack
     */
    static int pops(Instruction instruction) {
        return switch (instruction) {
            case FieldInstruction field -> (isPut(field) ? 1 : 0) + (isStatic(field.opcode()) ? 0 : 1);
            case InvokeInstruction call -> call.typeSymbol().parameterCount() + (isStatic(call.opcode()) ? 0 : 1);
            case InvokeDynamicInstruction call -> call.typeSymbol().parameterCount();
            case NewMultiArrayInstruction array -> array.dimensions();
            case ArrayLoadInstruction _ -> 2;
            case ArrayStoreInstruction _ -> 3;
            case OperatorInstruction operator -> isUnary(operator.opcode()) ? 1 : 2;
            case BranchInstruction branch when isGoto(branch) -> 0;
            case BranchInstruction branch -> branch.opcode().name().startsWith("IF_") ? 2 : 1;
            case LoadInstruction _, ConstantInstruction _, NewObjectInstruction _, IncrementInstruction _,
                 NopInstruction _ -> 0;
            default -> 1; // conversions, type checks, new arrays, stores, switches, synchronized blocks
        };
    }

    private static boolean isPut(FieldInstruction field) {
        return field.opcode() == Opcode.PUTFIELD || field.opcode() == Opcode.PUTSTATIC;
    }

    private static boolean isStatic(Opcode opcode) {
        return opcode == Opcode.GETSTATIC || opcode == Opcode.PUTSTATIC || opcode == Opcode.INVOKESTATIC;
    }

    private static boolean isUnary(Opcode opcode) {
        return switch (opcode) {
            case ARRAYLENGTH, INEG, LNEG, FNEG, DNEG -> true;
            default -> false;
        };
    }

    // -------------------------------------------------------------------------
    // Type of a value
    // -------------------------------------------------------------------------

    private Set<ClassDesc> typesOf(int origin) {
        return switch (code.get(origin)) {
            case FieldInstruction field -> Set.of(declared(field.typeSymbol(), signatureOf(field)));
            case LoadInstruction load -> {
                ClassDesc type = variableType(origin, load.slot());
                yield type == null ? null : Set.of(declared(type, variableSignature(origin, load.slot())));
            }
            case InvokeInstruction call -> resultTypes(origin, call);
            case TypeCheckInstruction cast -> castTypes(origin, cast.type().asSymbol());
            case NewObjectInstruction created -> Set.of(created.className().asSymbol());
            case ArrayLoadInstruction _ -> elementTypes(of(origin, 1));
            default -> Set.of(); // a constant, an array, a lambda or a number: no object of a student class
        };
    }

    /**
     * A value of a type variable with a bound of the JDK is cast to the bound, e.g. to {@code Comparable}; it stays a
     * value of any class.
     */
    private Set<ClassDesc> castTypes(int origin, ClassDesc type) {
        if (classes.model(StudentCode.internalName(type)) == null) {
            Set<ClassDesc> before = of(origin, 0);
            if (before != null && before.contains(OBJECT)) {
                return Set.of(OBJECT);
            }
        }
        return Set.of(type);
    }

    private static Set<ClassDesc> elementTypes(Set<ClassDesc> arrays) {
        if (arrays == null) {
            return null;
        }
        Set<ClassDesc> elements = new LinkedHashSet<>();
        arrays.stream().filter(ClassDesc::isArray).forEach(a -> elements.add(a.componentType()));
        return elements;
    }

    /**
     * Compilers leave out the cast of a generic result that is only needed as {@code Object}. The classes in the type
     * arguments show then what it is, e.g. {@code Node} for {@code nodes.get(0)} with a {@code List<Node>}.
     */
    private Set<ClassDesc> resultTypes(int origin, InvokeInstruction call) {
        ClassDesc type = call.typeSymbol().returnType();
        String signature = signatureOf(call);
        boolean ofStudent = isDeclaredByStudent(call);
        if (!type.equals(OBJECT) || ofStudent && !isTypeVariable(signature)) {
            return Set.of(declared(type, signature));
        }
        Set<ClassDesc> types = typeArguments(origin);
        return types == null && ofStudent ? Set.of(OBJECT) : types;
    }

    /**
     * @return the student classes in the type arguments of the value, and {@link #OBJECT} if there is a type variable;
     *         {@code null} if they are not known
     */
    private Set<ClassDesc> typeArguments(int origin) {
        return switch (code.get(origin)) {
            case FieldInstruction field -> typeArguments(signatureOf(field));
            case LoadInstruction load -> typeArguments(variableSignature(origin, load.slot()));
            case TypeCheckInstruction _ -> typeArguments(origin, 0);
            case InvokeInstruction call when signatureOf(call) != null && !isTypeVariable(signatureOf(call)) ->
                    typeArguments(signatureOf(call));
            case InvokeInstruction call when call.opcode() == Opcode.INVOKESTATIC -> {
                Set<ClassDesc> types = new LinkedHashSet<>();
                for (int i = 0; i < call.typeSymbol().parameterCount(); i++) {
                    Set<ClassDesc> argument = of(origin, i);
                    if (argument == null) {
                        yield null;
                    }
                    types.addAll(argument);
                    Set<ClassDesc> inArgument = typeArguments(origin, i);
                    if (inArgument != null) {
                        types.addAll(inArgument);
                    }
                }
                yield types;
            }
            case InvokeInstruction call -> typeArguments(origin, call.typeSymbol().parameterCount());
            default -> null;
        };
    }

    private Set<ClassDesc> typeArguments(int position, int depth) {
        return union(origins(position, depth), this::typeArguments);
    }

    private Set<ClassDesc> typeArguments(String signature) {
        if (signature == null) {
            return null;
        }
        Set<ClassDesc> types = new LinkedHashSet<>();
        Matcher names = TYPE_ARGUMENT.matcher(signature);
        while (names.find()) {
            if (names.group(1) == null) {
                types.add(OBJECT);
            }
            else if (classes.model(names.group(1)) != null) {
                types.add(ClassDesc.ofInternalName(names.group(1)));
            }
        }
        return types;
    }

    /**
     * @return the type, but {@link #OBJECT} (or an array of it) for a type variable whose bound is no student class
     */
    private ClassDesc declared(ClassDesc type, String signature) {
        ClassDesc element = type;
        int dimensions = 0;
        while (element.isArray()) {
            element = element.componentType();
            dimensions++;
        }
        boolean object = isTypeVariable(signature) && classes.model(StudentCode.internalName(element)) == null;
        return !object ? type : dimensions == 0 ? OBJECT : OBJECT.arrayType(dimensions);
    }

    private static boolean isTypeVariable(String signature) {
        return signature != null && signature.replace("[", "").startsWith("T");
    }

    private boolean isDeclaredByStudent(InvokeInstruction call) {
        return classes.findMethod(call.owner().asInternalName(), call.name().stringValue(),
                call.type().stringValue()) != null;
    }

    /**
     * @return the generic type of the result of a student method, {@code null} if it has none
     */
    private String signatureOf(InvokeInstruction call) {
        CodeCheck.Member method = classes.findMethod(call.owner().asInternalName(), call.name().stringValue(),
                call.type().stringValue());
        if (method == null) {
            return null;
        }
        return method.method().findAttribute(Attributes.signature()).map(s -> s.signature().stringValue())
                .map(s -> s.substring(s.lastIndexOf(')') + 1)).orElse(null);
    }

    /**
     * @return the generic type of a student field, {@code null} if it has none
     */
    private String signatureOf(FieldInstruction field) {
        return classes.nearest(field.owner().asInternalName(), c -> c.fields().stream()
                        .filter(f -> f.fieldName().equalsString(field.name().stringValue())).findFirst().orElse(null))
                .flatMap(f -> f.findAttribute(Attributes.signature())).map(s -> s.signature().stringValue())
                .orElse(null);
    }

    private ClassDesc variableType(int position, int slot) {
        for (CodeElement e : code) {
            if (e instanceof LocalVariable v && v.slot() == slot && isInScope(position, v.startScope(), v.endScope())) {
                return v.typeSymbol();
            }
        }
        return null;
    }

    private String variableSignature(int position, int slot) {
        for (CodeElement e : code) {
            if (e instanceof LocalVariableType v && v.slot() == slot
                    && isInScope(position, v.startScope(), v.endScope())) {
                return v.signature().stringValue();
            }
        }
        return null;
    }

    private boolean isInScope(int position, Label start, Label end) {
        return position(start) <= position && position < position(end);
    }
}
