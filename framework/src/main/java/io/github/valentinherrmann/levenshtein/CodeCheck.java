package io.github.valentinherrmann.levenshtein;

import java.lang.classfile.Attributes;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeElement;
import java.lang.classfile.Instruction;
import java.lang.classfile.MethodModel;
import java.lang.classfile.Opcode;
import java.lang.classfile.instruction.BranchInstruction;
import java.lang.classfile.instruction.InvokeDynamicInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.LineNumber;
import java.lang.classfile.instruction.LoadInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.DirectMethodHandleDesc;
import java.lang.constant.DirectMethodHandleDesc.Kind;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.AccessFlag;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Checks whether student code contains loops, streams or recursion. It looks only at how the code is written: it reads
 * the class files ({@link StudentCode}) and never runs or initializes the student's classes.
 */
final class CodeCheck {

    private static final String CONSTRUCTOR = "<init>";
    private static final String STATIC_INITIALIZER = "<clinit>";
    private static final String STREAM_PACKAGE = "java.util.stream";
    private static final ClassDesc OBJECTS = ClassDesc.of("java.util.Objects");
    private static final ClassDesc SWITCH_BOOTSTRAPS = ClassDesc.of("java.lang.runtime.SwitchBootstraps");

    private static final String TO_STRING = "toString";
    private static final String TO_STRING_TYPE = "()Ljava/lang/String;";

    /** Methods of the JDK that call {@code toString()} of their last argument if it is an {@code Object}. */
    private static final Set<String> TEXT_METHODS = Set.of("valueOf", "append", "insert", "print", "println");

    /** Methods of the JDK that call {@code toString()} of the objects that they get in an array. */
    private static final Set<String> FORMAT_METHODS = Set.of("format", "formatted", "printf");

    /**
     * A method, constructor or initializer of a student class; equal if class, name and descriptor are equal.
     *
     * @param owner the class that declares it
     * @param method its class file entry
     */
    record Member(ClassModel owner, MethodModel method) {

        private String id() {
            return owner.thisClass().asInternalName() + "." + method.methodName() + method.methodType();
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Member m && m.id().equals(id());
        }

        @Override
        public int hashCode() {
            return id().hashCode();
        }

        /**
         * @return the instructions and labels of the code, empty for a method without code
         */
        private List<CodeElement> code() {
            return method.code().map(c -> c.elementList()).orElse(List.of());
        }

        private boolean has(AccessFlag flag) {
            return method.flags().has(flag);
        }

        /**
         * @return the name shown to students, e.g. {@code Calculator.sum(int[])}, {@code Calculator(int)},
         *         {@code Calculator (static)} or {@code Calculator (Lambda)}
         */
        String name() {
            String className = className(owner.thisClass().asSymbol());
            String name = method.methodName().stringValue();
            if (name.equals(STATIC_INITIALIZER)) {
                return className + " (static)";
            }
            if (has(AccessFlag.SYNTHETIC) && name.startsWith("lambda$")) {
                return className + " (Lambda)";
            }
            String parameters = method.methodTypeSymbol().parameterList().stream()
                    .skip(name.equals(CONSTRUCTOR) ? hiddenParameters() : 0).map(CodeCheck::simpleName)
                    .collect(Collectors.joining(", ", "(", ")"));
            return className + (name.equals(CONSTRUCTOR) ? "" : "." + name) + parameters;
        }

        /**
         * @return how many parameters the compiler adds to a constructor: name and position of an enum constant, the
         *         outer object of an inner class
         */
        private int hiddenParameters() {
            if (owner.flags().has(AccessFlag.ENUM)) {
                return 2;
            }
            boolean inner = owner.findAttribute(Attributes.innerClasses()).stream().flatMap(a -> a.classes().stream())
                    .filter(c -> c.innerClass().equals(owner.thisClass()))
                    .anyMatch(c -> c.outerClass().isPresent() && !c.has(AccessFlag.STATIC));
            return inner ? 1 : 0;
        }
    }

    private final StudentCode classes;

    /**
     * Whether something is required: then calls of the JDK are also followed if only a JDK interface or nothing is
     * known about the type of the object, see {@link #addOverriding(Set, Set, String, String)}.
     */
    private final boolean required;

    /** The checked members in the order in which they are reached, each with the student methods it calls. */
    private final Map<Member, Set<Member>> calls = new LinkedHashMap<>();

    private CodeCheck(StudentCode classes, boolean required) {
        this.classes = classes;
        this.required = required;
    }

    /**
     * @param c a student class
     * @return the check of all code of the class and its nested, local and anonymous classes
     */
    static CodeCheck ofClass(Class<?> c) {
        CodeCheck check = new CodeCheck(StudentCode.of(c), false);
        String name = StudentCode.internalName(c);
        for (ClassModel model : check.classes.models()) {
            String other = model.thisClass().asInternalName();
            if (other.equals(name) || other.startsWith(name + "$")) {
                membersOf(model).forEach(m -> check.calls.put(m, Set.of()));
            }
        }
        return check;
    }

    /**
     * @param method a student method
     * @param required whether loops, streams or recursion are required (not forbidden)
     * @return the check of the method and all student methods it reaches
     */
    static CodeCheck ofMethod(Method method, boolean required) {
        CodeCheck check = new CodeCheck(StudentCode.of(method.getDeclaringClass()), required);
        ClassModel owner = check.classes.model(method.getDeclaringClass());
        Queue<Member> todo = new ArrayDeque<>();
        todo.add(new Member(owner, StudentCode.method(owner, method.getName(), StudentCode.descriptor(method))));
        while (!todo.isEmpty()) {
            Member member = todo.remove();
            if (!check.calls.containsKey(member)) {
                Set<Member> called = check.calledBy(member);
                check.calls.put(member, called);
                todo.addAll(called);
            }
        }
        return check;
    }

    /**
     * Fails if a checked member contains a loop.
     *
     * @param failure the block to complete and throw
     */
    void assertNoLoops(Failure failure) {
        Set<String> found = new LinkedHashSet<>();
        for (Member member : calls.keySet()) {
            for (int line : loopLines(member.code())) {
                found.add(Messages.CODE_LOOP.format(place(member.name(), line)));
            }
        }
        assertNothingFound(failure, Messages.CODE_NO_LOOPS, found);
    }

    /**
     * Fails if a checked member uses a stream.
     *
     * @param failure the block to complete and throw
     */
    void assertNoStreams(Failure failure) {
        assertNothingFound(failure, Messages.CODE_NO_STREAMS, streams());
    }

    /**
     * Fails if no checked member uses a stream.
     *
     * @param failure the block to complete and throw
     */
    void assertUsesStreams(Failure failure) {
        if (streams().isEmpty()) {
            throw failure.expectedText(Messages.CODE_USES_STREAMS.get())
                    .actualText(Messages.CODE_NO_STREAM_FOUND.get()).error();
        }
    }

    /**
     * Fails if no checked member calls itself, directly or through other members.
     *
     * @param failure the block to complete and throw
     */
    void assertRecursive(Failure failure) {
        if (!hasCycle()) {
            throw failure.expectedText(Messages.CODE_RECURSIVE.get())
                    .actualText(Messages.CODE_NOT_RECURSIVE.get()).error();
        }
    }

    private static void assertNothingFound(Failure failure, Messages expected, Collection<String> found) {
        if (!found.isEmpty()) {
            throw failure.expectedText(expected.get()).actualText(String.join("\n", found)).error();
        }
    }

    /**
     * @param member the name of a member
     * @param line a line number, 0 if it is not known
     * @return the member with the line, or only the member
     */
    static String place(String member, int line) {
        return line == 0 ? member : Messages.CODE_LINE.format(member, line);
    }

    /**
     * @param type a type
     * @return its simple name; nested classes with a dot, without the numbers of anonymous and local classes
     */
    private static String className(ClassDesc type) {
        return type.displayName()
                .replaceAll("\\$\\d+(?=\\$|\\[|$)", "") // anonymous
                .replaceAll("\\$\\d*", ".");
    }

    /**
     * @param type a type
     * @return its name without the outer classes, like {@link Class#getSimpleName()}
     */
    private static String simpleName(ClassDesc type) {
        String name = className(type);
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private static List<Member> membersOf(ClassModel owner) {
        return owner.methods().stream().map(m -> new Member(owner, m)).toList();
    }

    // -------------------------------------------------------------------------
    // Loops
    // -------------------------------------------------------------------------

    /**
     * A loop is a branch back to an earlier instruction, except for the one with which a {@code switch} with guarded
     * patterns goes on after a guard that does not apply.
     *
     * @return the line of every loop, sorted
     */
    private SortedSet<Integer> loopLines(List<CodeElement> code) {
        SortedSet<Integer> lines = new TreeSet<>();
        ValueTypes values = new ValueTypes(classes, code);
        for (int i = 0; i < code.size(); i++) {
            if (code.get(i) instanceof BranchInstruction branch) {
                int target = values.position(branch.target());
                if (target < i && !isSwitchRestart(code, target)) {
                    // depending on the compiler, the branch or its target is closer to the head of the loop
                    lines.add(Math.min(lineAt(code, i), lineAt(code, target)));
                }
            }
        }
        return lines;
    }

    /**
     * @return the line of the first instruction at or after the position, 0 if it is not known
     */
    private static int lineAt(List<CodeElement> code, int position) {
        int instruction = position;
        while (!(code.get(instruction) instanceof Instruction)) {
            instruction++;
        }
        for (int i = instruction; i >= 0; i--) {
            if (code.get(i) instanceof LineNumber number) {
                return number.line();
            }
        }
        return 0;
    }

    /**
     * @return whether the code at the position only loads values and then selects a case of a pattern {@code switch}
     */
    private static boolean isSwitchRestart(List<CodeElement> code, int position) {
        int i = position;
        while (code.get(i) instanceof LoadInstruction || !(code.get(i) instanceof Instruction)) {
            i++; // code never ends with a load instruction
        }
        return code.get(i) instanceof InvokeDynamicInstruction call
                && call.bootstrapMethod().owner().equals(SWITCH_BOOTSTRAPS);
    }

    // -------------------------------------------------------------------------
    // Streams
    // -------------------------------------------------------------------------

    /**
     * @return the first use of a stream in every checked member
     */
    private Set<String> streams() {
        Set<String> found = new LinkedHashSet<>();
        for (Member member : calls.keySet()) {
            List<CodeElement> code = member.code();
            for (int i = 0; i < code.size(); i++) {
                String call = streamCall(code.get(i));
                if (call != null) {
                    found.add(Messages.CODE_STREAM.format(place(member.name(), lineAt(code, i)), call));
                    break;
                }
            }
        }
        return found;
    }

    /**
     * @return the called or referenced method that belongs to a stream, e.g. {@code List.stream()}, or {@code null}
     */
    private static String streamCall(CodeElement e) {
        if (e instanceof InvokeInstruction call) {
            return streamCall(call.owner().asSymbol(), call.name().stringValue(), call.typeSymbol());
        }
        if (e instanceof InvokeDynamicInstruction dynamic) {
            return referencedMethod(dynamic).map(m -> streamCall(m.owner(), m.methodName(),
                    MethodTypeDesc.ofDescriptor(m.lookupDescriptor()))).orElse(null);
        }
        return null;
    }

    private static String streamCall(ClassDesc owner, String name, MethodTypeDesc type) {
        boolean stream = owner.packageName().equals(STREAM_PACKAGE)
                || type.returnType().packageName().equals(STREAM_PACKAGE);
        return stream ? className(owner) + "." + name + "()" : null;
    }

    // -------------------------------------------------------------------------
    // Calls and recursion
    // -------------------------------------------------------------------------

    /**
     * Repeatedly drops members that call no remaining member: only members on the way to a cycle are left.
     */
    private boolean hasCycle() {
        Map<Member, Set<Member>> left = new HashMap<>();
        calls.forEach((member, called) -> left.put(member, new LinkedHashSet<>(called)));
        boolean changed = true;
        while (changed) {
            left.values().forEach(called -> called.retainAll(left.keySet()));
            changed = left.values().removeIf(Set::isEmpty);
        }
        return !left.isEmpty();
    }

    /**
     * The values that a call takes from the operand stack.
     */
    private interface Operands {
        /**
         * @param depth how many values lie above the wanted one
         * @return the types that the value may have, {@code null} if they are not known
         */
        Set<ClassDesc> types(int depth);

        /**
         * @return the types of each argument that is passed in an array, e.g. of {@code String.format}
         */
        List<Set<ClassDesc>> variableArguments();
    }

    /**
     * @return the student methods that a member calls, or that it creates a lambda or method reference of
     */
    private Set<Member> calledBy(Member member) {
        Set<Member> called = new LinkedHashSet<>();
        List<CodeElement> code = member.code();
        ValueTypes values = new ValueTypes(classes, code);
        for (int i = 0; i < code.size(); i++) {
            if (code.get(i) instanceof InvokeInstruction call) {
                addCalled(called, values, i, call);
            }
            else if (code.get(i) instanceof InvokeDynamicInstruction dynamic) {
                referencedMethod(dynamic).ifPresent(m -> addReferenced(called, dynamic, m));
            }
        }
        return called;
    }

    private void addCalled(Set<Member> called, ValueTypes values, int position, InvokeInstruction call) {
        String owner = call.owner().asInternalName();
        String name = call.name().stringValue();
        String type = call.type().stringValue();
        boolean overridable = call.opcode() == Opcode.INVOKEVIRTUAL || call.opcode() == Opcode.INVOKEINTERFACE;
        if (classes.model(owner) != null) {
            addStudentCall(called, owner, name, type, overridable);
        }
        else {
            addLibraryCall(called, call.owner().asSymbol(), name, type, overridable, new Operands() {
                @Override
                public Set<ClassDesc> types(int depth) {
                    return values.of(position, depth);
                }

                @Override
                public List<Set<ClassDesc>> variableArguments() {
                    return values.ofArguments(position);
                }
            });
        }
    }

    /**
     * @return the method of a lambda or method reference; empty for other dynamic calls, e.g. a string concatenation or
     *         the methods of a record (they refer to its fields)
     */
    private static Optional<DirectMethodHandleDesc> referencedMethod(InvokeDynamicInstruction dynamic) {
        return dynamic.bootstrapArgs().stream()
                .filter(DirectMethodHandleDesc.class::isInstance).map(DirectMethodHandleDesc.class::cast)
                .filter(h -> h.lookupDescriptor().startsWith("(")).findFirst();
    }

    private void addReferenced(Set<Member> called, InvokeDynamicInstruction dynamic, DirectMethodHandleDesc handle) {
        String owner = StudentCode.internalName(handle.owner());
        boolean overridable = handle.kind() == Kind.VIRTUAL || handle.kind() == Kind.INTERFACE_VIRTUAL;
        if (classes.model(owner) != null) {
            addStudentCall(called, owner, handle.methodName(), handle.lookupDescriptor(), overridable);
            return;
        }
        // the object before :: (if it is an object) and the parameters of the functional interface
        List<ClassDesc> parameters = new ArrayList<>(dynamic.typeSymbol().parameterList());
        parameters.addAll(((MethodTypeDesc) dynamic.bootstrapArgs().get(2)).parameterList());
        addLibraryCall(called, handle.owner(), handle.methodName(), handle.lookupDescriptor(), overridable,
                new Operands() {
            @Override
            public Set<ClassDesc> types(int depth) {
                return Set.of(parameters.get(parameters.size() - 1 - depth));
            }

            @Override
            public List<Set<ClassDesc>> variableArguments() {
                return List.of();
            }
        });
    }

    /**
     * Adds the student methods that a method of the JDK calls: {@code toString()} for a text, {@code equals} and
     * {@code hashCode} for {@link java.util.Objects}, and the method itself if a student class overrides it.
     */
    private void addLibraryCall(Set<Member> called, ClassDesc owner, String name, String type, boolean overridable,
                                Operands operands) {
        int parameters = MethodTypeDesc.ofDescriptor(type).parameterCount();
        if (TEXT_METHODS.contains(name)
                && (type.startsWith("(Ljava/lang/Object;)") || type.startsWith("(ILjava/lang/Object;)"))) {
            addOverriding(called, operands.types(0), TO_STRING, TO_STRING_TYPE);
        }
        else if (FORMAT_METHODS.contains(name)) {
            operands.variableArguments().forEach(t -> addOverriding(called, t, TO_STRING, TO_STRING_TYPE));
        }
        else if (owner.equals(OBJECTS)) {
            switch (name) {
                case TO_STRING -> addOverriding(called, operands.types(parameters - 1), name, TO_STRING_TYPE);
                case "equals" -> addOverriding(called, operands.types(1), name, "(Ljava/lang/Object;)Z");
                case "hashCode" -> addOverriding(called, operands.types(0), name, "()I");
                case "hash" -> operands.variableArguments().forEach(t -> addOverriding(called, t, "hashCode", "()I"));
                default -> {
                }
            }
        }
        else if (overridable) {
            Set<ClassDesc> types = operands.types(parameters);
            boolean ownerSaysMore = types == null && !owner.equals(ValueTypes.OBJECT);
            addOverriding(called, ownerSaysMore ? Set.of(owner) : types, name, type);
        }
    }

    /**
     * Adds the methods that a call of the JDK may run for an object of one of the types. A value declared as
     * {@code Object} or with a type variable, e.g. the content of a list, does not lead to any student class. If
     * something is required, a value of unknown type counts as an object of every student class, and one of a JDK
     * interface as an object of every student class that implements it.
     *
     * @param types the types the object may have, {@code null} if they are not known
     */
    private void addOverriding(Set<Member> called, Set<ClassDesc> types, String name, String descriptor) {
        if (types == null) {
            if (required) {
                classes.models().forEach(c -> addOverriding(called, c, name, descriptor));
            }
            return;
        }
        for (ClassDesc type : types) {
            String internalName = StudentCode.internalName(type);
            if (classes.model(internalName) != null) {
                addOverridable(called, internalName, name, descriptor);
            }
            else if (required && !type.equals(ValueTypes.OBJECT)) {
                addOverridingOfSubtypes(called, internalName, name, descriptor);
            }
        }
    }

    private void addStudentCall(Set<Member> called, String owner, String name, String type, boolean overridable) {
        if (overridable) {
            addOverridable(called, owner, name, type);
            return;
        }
        Member member = classes.findMethod(owner, name, type);
        if (member == null) {
            return;
        }
        called.add(member);
        if (name.equals(CONSTRUCTOR) && member.owner().findAttribute(Attributes.enclosingMethod()).isPresent()) {
            called.addAll(membersOf(member.owner())); // a local or anonymous class is part of the calling method
        }
    }

    /**
     * Adds the method that the student type declares or inherits and those that its subtypes have instead.
     */
    private void addOverridable(Set<Member> called, String type, String name, String descriptor) {
        Member declared = classes.findMethod(type, name, descriptor);
        if (declared != null) {
            called.add(declared);
            if (declared.has(AccessFlag.PRIVATE)) {
                return;
            }
        }
        addOverridingOfSubtypes(called, type, name, descriptor);
    }

    private void addOverridingOfSubtypes(Set<Member> called, String type, String name, String descriptor) {
        for (ClassModel c : classes.models()) {
            if (classes.isSubtype(c.thisClass().asInternalName(), type)) {
                addOverriding(called, c, name, descriptor);
            }
        }
    }

    private void addOverriding(Set<Member> called, ClassModel c, String name, String descriptor) {
        Member overriding = classes.findMethod(c.thisClass().asInternalName(), name, descriptor);
        if (overriding != null && !overriding.has(AccessFlag.PRIVATE) && !overriding.has(AccessFlag.STATIC)) {
            called.add(overriding);
        }
    }
}
