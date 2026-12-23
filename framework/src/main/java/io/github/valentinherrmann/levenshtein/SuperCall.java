package io.github.valentinherrmann.levenshtein;

import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeElement;
import java.lang.classfile.Instruction;
import java.lang.classfile.Label;
import java.lang.classfile.MethodModel;
import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.ConvertInstruction;
import java.lang.classfile.instruction.ExceptionCatch;
import java.lang.classfile.instruction.FieldInstruction;
import java.lang.classfile.instruction.IncrementInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.LoadInstruction;
import java.lang.classfile.instruction.LocalVariable;
import java.lang.classfile.instruction.NewObjectInstruction;
import java.lang.classfile.instruction.StackInstruction;
import java.lang.classfile.instruction.StoreInstruction;
import java.lang.classfile.instruction.TypeCheckInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * What a constructor of the student passes to {@code super(...)}. The class file is only read ({@link StudentCode}):
 * no student code runs.
 *
 * @param args the arguments, without the object itself; those of the last constructor if it is reached through
 *             {@code this(...)}. Empty for {@code super()}
 * @param types the parameter types of the superclass constructor
 * @param used the parameters from which something is computed or on which something depends before the call
 * @param line the line of the call of {@code super(...)} or {@code this(...)} in the constructor, 0 if it is not known
 */
record SuperCall(List<Value> args, List<ClassDesc> types, Set<Integer> used, int line) {

    private static final String CONSTRUCTOR = "<init>";

    private static final Value COMPUTED = new Value(-1, null);

    /**
     * An argument: the unchanged parameter with this position, a constant, or a computed value (neither of them).
     *
     * @param param the position of the parameter, -1 for another value
     * @param constant the constant or the {@link StaticField} that is read, {@code null} for another value
     */
    record Value(int param, Object constant) {
    }

    /** A static field that the constructor only reads. */
    private record StaticField(String owner, String name) {

        private static StaticField of(FieldInstruction field) {
            return new StaticField(field.owner().asInternalName(), field.name().stringValue());
        }
    }

    /**
     * @param classes the student's class files
     * @param owner the class of the constructor
     * @param constructor a constructor
     * @return what it passes to the constructor of the superclass, also through {@code this(...)}
     */
    static SuperCall of(StudentCode classes, ClassModel owner, MethodModel constructor) {
        Flow flow = new Flow(classes, constructor);
        if (flow.call < 0) { // the constructor always throws before the call, so the compiler left it out
            return new SuperCall(List.of(), List.of(), Set.of(), 0);
        }
        InvokeInstruction call = (InvokeInstruction) flow.code.get(flow.call);
        Set<Integer> used = flow.used();
        List<Value> args = flow.arguments(used);
        int line = CodeCheck.lineAt(flow.code, flow.call);
        if (!call.owner().equals(owner.thisClass())) {
            return new SuperCall(args, call.typeSymbol().parameterList(), used, line);
        }
        SuperCall next = of(classes, owner, StudentCode.method(owner, CONSTRUCTOR, call.type().stringValue()));
        Flow.addParameters(next.used.stream().map(args::get).toList(), used);
        return new SuperCall(next.args.stream().map(a -> a.param() < 0 ? a : args.get(a.param())).toList(), next.types,
                used, line);
    }

    /**
     * @param derived whether a value computed from the parameter is accepted, too
     * @param params the positions of the wanted parameters
     * @return whether all of them are passed, those for the same type of the superclass constructor in this order
     */
    boolean passes(boolean derived, int... params) {
        List<Value> free = new ArrayList<>(args);
        Map<ClassDesc, Integer> last = new HashMap<>();
        for (int param : params) {
            Value wanted = new Value(param, null);
            int found = IntStream.range(0, free.size())
                    .filter(i -> free.get(i).equals(wanted) && i > last.getOrDefault(types.get(i), -1)).findFirst()
                    .orElse(-1);
            if (found >= 0) {
                free.set(found, COMPUTED);
                last.put(types.get(found), found);
            }
            else if (!derived || free.contains(wanted) || !used.contains(param) || !args.contains(COMPUTED)) {
                return false;
            }
        }
        return true;
    }

    /**
     * @param parameterName the name of the parameter with a position, {@code null} for one that the compiler added
     * @return the call as shown to students, e.g. {@code super(manufacturer, 2020)}
     */
    String describe(IntFunction<String> parameterName) {
        return IntStream.range(0, args.size())
                .filter(i -> args.get(i).param() < 0 || parameterName.apply(args.get(i).param()) != null)
                .mapToObj(i -> describe(args.get(i), types.get(i), parameterName))
                .collect(Collectors.joining(", ", "super(", ")"));
    }

    private static String describe(Value value, ClassDesc type, IntFunction<String> parameterName) {
        return switch (value.constant()) {
            case null -> value.param() < 0 ? Messages.SUPER_COMPUTED.get() : parameterName.apply(value.param());
            case StaticField field -> field.name();
            case ClassDesc c -> c.displayName() + ".class";
            // the class file stores a boolean or char as a number
            case Integer i when isType(type, ConstantDescs.CD_boolean, ConstantDescs.CD_Boolean) ->
                    Failure.format(i != 0);
            case Integer i when isType(type, ConstantDescs.CD_char, ConstantDescs.CD_Character) ->
                    Failure.format((char) i.intValue());
            case Object constant -> constant.equals(ConstantDescs.NULL) ? "null" : Failure.format(constant);
        };
    }

    private static boolean isType(ClassDesc type, ClassDesc primitive, ClassDesc box) {
        return type.equals(primitive) || type.equals(box);
    }

    /**
     * @param constructor a constructor
     * @param param the position of a parameter
     * @param hidden how many parameters the compiler added before the first one of the student
     * @return its name in the student's code, or a text with its number if the class file does not contain it
     */
    static String parameterName(MethodModel constructor, int param, int hidden) {
        int slot = slots(constructor).get(param);
        return constructor.code().stream().flatMap(c -> c.elementStream())
                .filter(e -> e instanceof LocalVariable v && v.slot() == slot)
                .map(e -> ((LocalVariable) e).name().stringValue()).findFirst()
                .orElseGet(() -> Messages.PARAMETER.format(param - hidden + 1));
    }

    /**
     * @return the number of the local variable of each parameter; {@code long} and {@code double} take two numbers
     */
    private static List<Integer> slots(MethodModel constructor) {
        List<Integer> slots = new ArrayList<>();
        int slot = 1; // after the object itself
        for (ClassDesc type : constructor.methodTypeSymbol().parameterList()) {
            slots.add(slot);
            slot += TypeKind.from(type).slotSize();
        }
        return slots;
    }

    /**
     * Follows the values in the code before the call of {@code super(...)} or {@code this(...)} back to where they come
     * from: the instruction that computed them or the parameter. A source is the position of the instruction, or
     * {@code -1 - slot} for the local variable of a parameter. If a value may have several different sources, e.g. in
     * a conditional expression, it counts as computed.
     */
    private static final class Flow {

        private final List<CodeElement> code;
        private final List<Integer> parameterSlots;
        private final ValueTypes values;

        /** The position of the call of {@code super(...)} or {@code this(...)}, -1 if the code does not reach it. */
        private int call = -1;

        /** The positions that are reached before the call, each with those that may come directly before it. */
        private final Map<Integer, Set<Integer>> before = new TreeMap<>();

        private Flow(StudentCode classes, MethodModel constructor) {
            this.code = constructor.code().orElseThrow().elementList();
            this.parameterSlots = slots(constructor);
            this.values = new ValueTypes(classes, code);
            follow();
        }

        private void follow() {
            List<ExceptionCatch> handlers = code.stream().filter(ExceptionCatch.class::isInstance)
                    .map(ExceptionCatch.class::cast).toList();
            Queue<Integer> todo = new ArrayDeque<>(List.of(0));
            before.put(0, new TreeSet<>());
            while (!todo.isEmpty()) {
                int position = todo.remove();
                if (isConstructorCall(position)) {
                    call = position;
                    continue;
                }
                for (int next : next(position, handlers)) {
                    if (!before.containsKey(next)) {
                        before.put(next, new TreeSet<>());
                        todo.add(next);
                    }
                    before.get(next).add(position);
                }
            }
        }

        private List<Integer> next(int position, List<ExceptionCatch> handlers) {
            List<Integer> next = new ArrayList<>();
            boolean ends = false;
            if (code.get(position) instanceof Instruction instruction) {
                ValueTypes.targets(instruction).forEach(t -> next.add(values.position(t)));
                ends = ValueTypes.endsPath(instruction);
                if (!(instruction instanceof StoreInstruction)) { // it cannot throw
                    handlers.stream().filter(h -> isBetween(position, h.tryStart(), h.tryEnd()))
                            .forEach(h -> next.add(values.position(h.handler())));
                }
            }
            if (!ends && position + 1 < code.size()) {
                next.add(position + 1);
            }
            return next;
        }

        private boolean isBetween(int position, Label start, Label end) {
            return values.position(start) <= position && position < values.position(end);
        }

        /**
         * @return whether the instruction calls {@code super(...)} or {@code this(...)}, not the constructor of a new
         *         object
         */
        private boolean isConstructorCall(int position) {
            return code.get(position) instanceof InvokeInstruction c && c.name().equalsString(CONSTRUCTOR)
                    && sources(position, c.typeSymbol().parameterCount()).stream()
                            .noneMatch(s -> s >= 0 && code.get(s) instanceof NewObjectInstruction);
        }

        /**
         * @param used gets the parameters that are only passed under a condition
         * @return the arguments of the call
         */
        private List<Value> arguments(Set<Integer> used) {
            int count = ((InvokeInstruction) code.get(call)).typeSymbol().parameterCount();
            List<Value> args = new ArrayList<>();
            for (int i = count - 1; i >= 0; i--) {
                Set<Value> possible = valuesOf(sources(call, i));
                args.add(possible.size() == 1 ? possible.iterator().next() : COMPUTED);
                if (possible.size() > 1) {
                    addParameters(possible, used);
                }
            }
            return args;
        }

        /**
         * @return the parameters that an instruction before the call uses for something else than passing them on
         */
        private Set<Integer> used() {
            Set<Integer> used = new TreeSet<>();
            for (int position : before.keySet()) {
                if (position != call && code.get(position) instanceof Instruction instruction) {
                    addParameters(valuesOf(sourcesUsedBy(position, instruction)), used);
                }
            }
            return used;
        }

        private static void addParameters(Collection<Value> values, Set<Integer> used) {
            values.stream().map(Value::param).filter(i -> i >= 0).forEach(used::add);
        }

        private Set<Integer> sourcesUsedBy(int position, Instruction instruction) {
            return switch (instruction) {
                case StackInstruction _, StoreInstruction _ -> Set.of();
                case IncrementInstruction increment -> sources(assigned(position, increment.slot()));
                default -> {
                    int passedOn = passedOn(instruction);
                    Set<Integer> sources = new TreeSet<>();
                    for (int i = 0; i < ValueTypes.pops(instruction); i++) {
                        if (i != passedOn) {
                            sources.addAll(sources(position, i));
                        }
                    }
                    yield sources;
                }
            };
        }

        private Set<Value> valuesOf(Set<Integer> sources) {
            return sources.stream().map(this::valueOf).collect(Collectors.toSet());
        }

        private Value valueOf(int source) {
            if (source < 0) {
                return new Value(parameterSlots.indexOf(-1 - source), null);
            }
            return switch (code.get(source)) {
                case ConstantInstruction constant -> new Value(-1, constant.constantValue());
                case FieldInstruction field when field.opcode() == Opcode.GETSTATIC && !isAssigned(field) ->
                        new Value(-1, StaticField.of(field));
                default -> COMPUTED;
            };
        }

        /** @return whether the constructor itself writes this static field before the call */
        private boolean isAssigned(FieldInstruction read) {
            return before.keySet().stream().map(code::get)
                    .anyMatch(e -> e instanceof FieldInstruction f && f.opcode() == Opcode.PUTSTATIC
                            && StaticField.of(f).equals(StaticField.of(read)));
        }

        /**
         * @param position the position of an instruction
         * @param depth how many values lie above the wanted one on the operand stack before this instruction
         * @return where the value may come from, empty if it is not known
         */
        private Set<Integer> sources(int position, int depth) {
            return sources(values.origins(position, depth));
        }

        private Set<Integer> sources(Set<Integer> origins) {
            Set<Integer> sources = new TreeSet<>();
            Set<Integer> seen = new HashSet<>(origins);
            Queue<Integer> todo = new ArrayDeque<>(origins);
            while (!todo.isEmpty()) {
                int origin = todo.remove();
                Set<Integer> earlier = earlier(origin);
                if (earlier.isEmpty()) {
                    sources.add(origin);
                }
                earlier.stream().filter(seen::add).forEach(todo::add);
            }
            return sources;
        }

        /**
         * @return the origins of the value that the instruction passes on unchanged, empty if it computes a value
         */
        private Set<Integer> earlier(int origin) {
            if (origin < 0) {
                return Set.of();
            }
            Instruction instruction = (Instruction) code.get(origin);
            if (instruction instanceof LoadInstruction load) {
                return assigned(origin, load.slot());
            }
            int passedOn = passedOn(instruction);
            return passedOn < 0 ? Set.of() : values.origins(origin, passedOn);
        }

        /**
         * @return the origins of the values that the local variable may have: of the assigned values, the position of
         *         an increment, or the parameter
         */
        private Set<Integer> assigned(int position, int slot) {
            Set<Integer> origins = new TreeSet<>();
            Set<Integer> seen = new HashSet<>();
            Queue<Integer> todo = new ArrayDeque<>(List.of(position));
            while (!todo.isEmpty()) {
                int current = todo.remove();
                if (current == 0) {
                    origins.add(-1 - slot);
                }
                for (int previous : before.getOrDefault(current, Set.of())) {
                    if (code.get(previous) instanceof StoreInstruction store && store.slot() == slot) {
                        Set<Integer> stored = values.origins(previous, 0);
                        origins.addAll(stored.isEmpty() ? Set.of(previous) : stored);
                    }
                    else if (code.get(previous) instanceof IncrementInstruction i && i.slot() == slot) {
                        origins.add(previous);
                    }
                    else if (seen.add(previous)) {
                        todo.add(previous);
                    }
                }
            }
            return origins;
        }

        /**
         * @return how many values lie above the one that the instruction passes on unchanged, -1 if it computes a value
         */
        private static int passedOn(Instruction instruction) {
            return switch (instruction) {
                case TypeCheckInstruction check when check.opcode() == Opcode.CHECKCAST -> 0;
                case ConvertInstruction conversion when isImplicit(conversion.opcode()) -> 0;
                case InvokeInstruction c when isBoxing(c) || isUnboxing(c) -> 0;
                case InvokeInstruction c when c.owner().asInternalName().equals("java/util/Objects")
                        && c.name().equalsString("requireNonNull") -> c.typeSymbol().parameterCount() - 1;
                default -> -1;
            };
        }

        private static boolean isImplicit(Opcode conversion) {
            return switch (conversion) {
                case I2L, I2F, I2D, L2F, L2D, F2D -> true;
                default -> false;
            };
        }

        /** @return whether the call is one like {@code Integer.valueOf(int)} */
        private static boolean isBoxing(InvokeInstruction call) {
            MethodTypeDesc type = call.typeSymbol();
            return call.name().equalsString("valueOf") && type.parameterCount() == 1
                    && isBox(call, type.parameterType(0));
        }

        /** @return whether the call is one like {@code Integer.intValue()} */
        private static boolean isUnboxing(InvokeInstruction call) {
            ClassDesc type = call.typeSymbol().returnType();
            return call.name().equalsString(type.displayName() + "Value") && isBox(call, type);
        }

        private static boolean isBox(InvokeInstruction call, ClassDesc primitive) {
            return call.owner().asSymbol().equals(switch (TypeKind.fromDescriptor(primitive.descriptorString())) {
                case BOOLEAN -> ConstantDescs.CD_Boolean;
                case BYTE -> ConstantDescs.CD_Byte;
                case CHAR -> ConstantDescs.CD_Character;
                case SHORT -> ConstantDescs.CD_Short;
                case INT -> ConstantDescs.CD_Integer;
                case LONG -> ConstantDescs.CD_Long;
                case FLOAT -> ConstantDescs.CD_Float;
                case DOUBLE -> ConstantDescs.CD_Double;
                case REFERENCE, VOID -> null;
            });
        }
    }
}
