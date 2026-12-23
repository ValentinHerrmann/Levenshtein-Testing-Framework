package io.github.valentinherrmann.levenshtein.fixtures;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Student classes for the checks of loops, streams and recursion. The tests read them as compiled by {@code javac} and
 * by {@code ajc}, so this file uses only the JDK. A comment {@code // loop name} marks the line expected for a loop.
 */
public class CodeFixtures {

    /** Its package-private methods cannot be overridden in another package. */
    public static class Steps {
        void privateStep(int n) {
        }

        void staticStep(int n) {
        }

        void run(int n) {
            privateStep(n);
            staticStep(n);
        }
    }
}

class CodeLoops {
    static int forLoop(int n) {
        int s = 0;
        for (int i = 0; i < n; i++) { // loop forLoop
            s += i;
        }
        return s;
    }

    static int whileLoop(int n) {
        while (n > 3) { // loop whileLoop
            n /= 2;
        }
        return n;
    }

    static int doWhileLoop(int n) {
        do n--; while (n > 0); // loop doWhileLoop
        return n;
    }

    static int multiLineDoWhile(int n) {
        do { // loop multiLineDoWhile
            n--;
            n--;
        } while (n > 0);
        return n;
    }

    static int forEachList(List<Integer> list) {
        int s = 0;
        for (int i : list) { // loop forEachList
            s += i;
        }
        return s;
    }

    static int forEachArray(int[] array) {
        int s = 0;
        for (int i : array) { // loop forEachArray
            s += i;
        }
        return s;
    }

    static void endless() {
        while (true) { // loop endless
        }
    }

    static int multiLineHeader(int n) {
        for (int i = 0; // loop multiLineHeader
             i < n;
             i++) {
            n--;
        }
        return n;
    }

    static int tryFinallyInLoop(int n) {
        while (n > 0) { // loop tryFinallyInLoop
            try {
                n--;
            }
            finally {
                n--;
            }
        }
        return n;
    }

    static int guardedSwitchInLoop(List<Object> values) {
        int n = 0;
        for (Object o : values) { // loop guardedSwitchInLoop
            switch (o) {
                case Integer i when i > 3:
                    continue;
                default:
                    n++;
            }
        }
        return n;
    }

    static int guardedSwitchFirstInLoop(Object o) {
        while (true) { // loop guardedSwitchFirstInLoop
            switch (o) {
                case Integer i when i > 5:
                    return 1;
                case String s:
                    o = s.length();
                    break;
                default:
                    return 0;
            }
        }
    }

    static int switchAsCondition(Object o) {
        while (switch (o) { case Integer i when i > 5 -> true; default -> false; }) { // loop switchAsCondition
            o = 3;
        }
        return 1;
    }

    static int continueInSwitch(int n) {
        while (true) { // loop continueInSwitch
            switch (n) {
                case 1:
                    n = 7;
                    continue;
                default:
                    return n;
            }
        }
    }

    static int loopInGuardedCase(Object o) {
        switch (o) {
            case Integer i when i > 3:
                int s = i;
                for (int k : new int[3]) { // loop loopInGuardedCase
                    s += k;
                }
                return s;
            default:
                return 0;
        }
    }

    static int loopBeforeStringConcatenation(int n) {
        while (n > 0) { // loop loopBeforeStringConcatenation
            n = ("a" + n).length() - 2;
        }
        return n;
    }

    static int labelled(int n) {
        int s = 0;
        outer:
        for (int i = 0; i < n; i++) { // loop labelledOuter
            for (int j = 0; j < n; j++) { // loop labelledInner
                if (j > i) {
                    continue outer;
                }
                s++;
            }
        }
        return s;
    }

    static int endsInTheFirstRound(int[] array) {
        for (int x : array) {
            return x;
        }
        return 0;
    }

    static int callsWovenName(int n) {
        return ajc$hidden(n);
    }

    static int ajc$hidden(int n) {
        while (n > 5) { // loop wovenName
            n--;
        }
        return n;
    }

    static int callsLambdaName(int n) {
        return lambda$own(n);
    }

    static int lambda$own(int n) {
        while (n > 5) { // loop lambdaName
            n--;
        }
        return n;
    }

    int several(int n) {
        for (int i = 0; i < n; i++) { // loop several1
            n--;
        }
        severalHelper(n);
        while (n > 0) { // loop several2
            if (n == 3) {
                n -= 2;
                continue;
            }
            if (n == 5) {
                continue;
            }
            n--;
        }
        return severalHelper(n);
    }

    private int severalHelper(int n) {
        while (n > 8) { // loop severalHelper
            n--;
        }
        return n;
    }

    Runnable twoLambdasInOneLine(int n) {
        Runnable a = () -> { while (n > 0) { } }, b = () -> { while (n > 1) { } }; // loop twoLambdasInOneLine
        return n > 3 ? a : b;
    }
}

/** No method and no constructor of this class contains a loop. */
class CodeNoLoops {
    record Box(Object value) {
    }

    record Pair(Object left, Object right) {
    }

    enum Color {
        RED, GREEN, BLUE
    }

    int limit;

    static void empty() {
    }

    static boolean conditions(int a, int b) {
        boolean r = a > 0 ? b > 0 || a > 3 && !(b < 2) : (a < b ? a == 1 : b != 2);
        return !r;
    }

    static int assertion(int n) {
        assert n > 0 && n < 10 : "x" + n;
        return n;
    }

    static int nestedFinally(String s) {
        try {
            return Integer.parseInt(s);
        }
        catch (NumberFormatException e) {
            if (s == null) {
                return 1;
            }
            throw e;
        }
        finally {
            try {
                s.length();
            }
            finally {
                System.out.println();
            }
        }
    }

    static int tryWithResources(AutoCloseable a, AutoCloseable b) throws Exception {
        try (a; b) {
            return a.hashCode();
        }
        catch (IllegalStateException | IllegalArgumentException e) {
            return 3;
        }
        finally {
            b.close();
        }
    }

    static int synchronizedBlocks(Object o) {
        synchronized (o) {
            if (o.hashCode() > 3) {
                return 1;
            }
            synchronized (CodeNoLoops.class) {
                return 2;
            }
        }
    }

    static int labelledBlock(int n) {
        block:
        {
            if (n > 3) {
                break block;
            }
            n++;
        }
        return n;
    }

    static int intSwitch(int n) {
        return switch (n) {
            case 1, 2 -> 1;
            case 1000 -> 2;
            default -> 0;
        };
    }

    static int stringSwitch(String s) {
        switch (s) {
            case "a":
                return 1;
            case "Aa":
            case "BB":
                return 2;
            default:
                return 3;
        }
    }

    static int enumSwitch(Color c) {
        return switch (c) {
            case RED -> 1;
            case GREEN -> 2;
            case BLUE -> 3;
        };
    }

    static int guardedEnumSwitch(Color c, int n) {
        return switch (c) {
            case RED -> 1;
            case Color x when n > 3 -> 2;
            case GREEN -> 3;
            case BLUE -> 4;
        };
    }

    static int guardedStringSwitch(String s, int n) {
        return switch (s) {
            case "a" -> 1;
            case String t when n > 2 -> 2;
            case "b" -> 3;
            default -> 4;
        };
    }

    static int guardedSwitch(Object o) {
        return switch (o) {
            case null -> 0;
            case Integer i when i > 5 -> 1;
            case Integer i when i < 0 -> 2;
            case String s when s.isEmpty() -> 3;
            case int[] array when array.length > 2 -> 4;
            default -> 5;
        };
    }

    static int recordPatterns(Object o) {
        return switch (o) {
            case Pair(Box(Integer a), Box(String b)) when a > b.length() -> 1;
            case Pair(Box(var a), String s) when s.isEmpty() -> 2;
            case Pair(var a, var b) when a == b -> {
                try {
                    yield 3;
                }
                finally {
                    o.hashCode();
                }
            }
            case null, default -> 0;
        };
    }

    static int instanceofPattern(Object o) {
        if (o instanceof Pair(Box(String s), Pair(var x, Integer i)) && s.length() > i) {
            return i;
        }
        return 0;
    }

    static int switchInGuard(Object o) {
        return switch (o) {
            case Integer i when switch (o) {
                case Integer j when j > 3 -> true;
                default -> false;
            } -> 1;
            default -> 0;
        };
    }

    int selectorFromACall() {
        return switch (this.select()) {
            case String s when s.length() > limit -> 1;
            case Integer i when i > this.limit -> 2;
            default -> 3;
        };
    }

    Object select() {
        return this;
    }
}

// ---------------------------------------------------------------- reached and unreached code

interface CodeTask {
    void work(int n);

    default void defaultWork(int n) {
        while (n > 0) { // loop defaultWork
            n--;
        }
    }
}

class CodeLoopTask implements CodeTask {
    public void work(int n) {
        while (n > 0) { // loop work
            n--;
        }
    }
}

interface CodeInheritedTask {
    void inheritedWork(int n);
}

class CodeWorkBase {
    public void inheritedWork(int n) {
        while (n > 0) { // loop inheritedWork
            n--;
        }
    }
}

/** Implements the interface with a method of its superclass. */
class CodeInheritingWorker extends CodeWorkBase implements CodeInheritedTask {
}

class CodeReachBase {
    void inherited(int n) {
        while (n > 0) { // loop inherited
            n--;
        }
    }

    void overridden(int n) {
        while (n > 0) { // loop overridden
            n--;
        }
    }
}

class CodeOther {
    static void run(int n) {
        while (n > 0) { // loop otherClass
            n--;
        }
    }
}

class CodeUsed {
    CodeUsed(int n) {
        while (n > 0) { // loop constructor
            n--;
        }
    }
}

class CodePrinter {
    static void print(Object o) {
        while (o != null) { // loop print
            o = null;
        }
    }
}

class CodeInitialized {
    int sum;

    {
        for (int i = 0; i < 3; i++) { // loop initializer
            sum += i;
        }
    }
}

class CodeReach extends CodeReachBase {
    void helper(int n) {
        privateHelper(n);
    }

    private void privateHelper(int n) {
        while (n > 0) { // loop helper
            n--;
        }
    }

    void overload(int n) {
        overload(n, "a");
    }

    private void overload(int n, String text) {
        while (n > 0) { // loop overload
            n--;
        }
    }

    void otherClass(int n) {
        CodeOther.run(n);
    }

    void superclass(int n) {
        inherited(n);
    }

    @Override
    void overridden(int n) {
        super.overridden(n);
    }

    void implementation(CodeTask task) {
        task.work(1);
    }

    void ownPrint(Object o) {
        CodePrinter.print(o);
    }

    Object interfaceReference(CodeTask task) {
        IntConsumer f = task::work;
        return f;
    }

    void inheritedImplementation(CodeInheritedTask task) {
        task.inheritedWork(1);
    }

    void defaultMethod(CodeTask task) {
        task.defaultWork(1);
    }

    Object constructor() {
        return new CodeUsed(3);
    }

    Object constructorReference() {
        IntFunctionOfUsed f = CodeUsed::new;
        return f.apply(3);
    }

    interface IntFunctionOfUsed {
        CodeUsed apply(int n);
    }

    Object fieldInitializer() {
        return new CodeInitialized();
    }

    Object lambda() {
        IntUnaryOperator f = n -> {
            while (n > 0) { // loop lambda
                n--;
            }
            return n;
        };
        return f;
    }

    Object methodReference() {
        IntUnaryOperator f = this::referenced;
        return f;
    }

    private int referenced(int n) {
        while (n > 0) { // loop referenced
            n--;
        }
        return n;
    }

    Object anonymousClass() {
        return new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                while (a > b) { // loop anonymous
                    b++;
                }
                return a;
            }
        };
    }

    Object localClass() {
        class Local {
            void run(int n) {
                while (n > 0) { // loop local
                    n--;
                }
            }
        }
        return new Local();
    }
}

class CodeLoopComparator implements Comparator<Integer> {
    @Override
    public int compare(Integer a, Integer b) {
        while (a > b) {
            b++;
        }
        return a;
    }
}

class CodeUnreached {
    static int sum;

    static {
        for (int i = 0; i < 3; i++) {
            sum += i;
        }
    }

    void noCall() {
    }

    void run(int n) {
        while (n > 0) {
            n--;
        }
    }

    void namedComparator(List<Integer> list) {
        Collections.sort(list, new CodeLoopComparator());
    }

    void sameNameInAnUnrelatedClass(CodeQuiet quiet) {
        quiet.run(3);
    }

    void privateInASubclass(CodeQuiet quiet) {
        quiet.callsOwnPrivate(3);
    }

    Object constructorOfASubclass() {
        Supplier<CodeQuiet> f = CodeQuiet::new;
        return f;
    }

    int jdkType(Comparator<Integer> comparator) {
        return comparator.compare(1, 2);
    }

    void noTextNeeded(List<Object> list, CodeLoopText text) {
        list.add(text);
    }

    int staticMethodOfALocalClass(int n) {
        class Local {
            static int quiet(int k) {
                return k + 1;
            }

            void run(int k) {
                while (k > 0) {
                    k--;
                }
            }
        }
        return Local.quiet(n);
    }
}

class CodeQuiet {
    void run(int n) {
    }

    void callsOwnPrivate(int n) {
        ownPrivate(n);
    }

    private void ownPrivate(int n) {
    }
}

class CodeQuietSubclass extends CodeQuiet {
    CodeQuietSubclass() {
        for (int i = 0; i < 3; i++) {
            ownPrivate(i);
        }
    }

    void ownPrivate(int n) {
        while (n > 0) {
            n--;
        }
    }
}

class CodeNest {
    static int sum;

    static {
        for (int i = 0; i < 3; i++) { // loop nestStatic
            sum += i;
        }
    }

    CodeNest(int n) {
        while (n > 0) { // loop nestConstructor
            n--;
        }
    }

    Object lambda() {
        IntUnaryOperator f = n -> {
            while (n > 0) { // loop nestLambda
                n--;
            }
            return n;
        };
        return f;
    }

    Object anonymous() {
        return new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                while (a > b) { // loop nestAnonymous
                    b++;
                }
                return a;
            }
        };
    }

    Object local() {
        class Local {
            void run(int[] array, CodeNest.Inner[] inner) {
                while (array[0] > 0) { // loop nestLocal
                    array[0]--;
                }
            }
        }
        return new Local();
    }

    static class Inner {
        void run(int n) {
            while (n > 0) { // loop nestInner
                n--;
            }
            CodeNestOther.run(3);
        }
    }
}

class CodeNestOther {
    static void run(int n) {
        while (n > 0) {
            n--;
        }
    }
}

// ---------------------------------------------------------------- streams

class CodeStreams {
    static int list(List<Integer> list) {
        return list.stream() // stream list
                .filter(x -> x > 0)
                .mapToInt(Integer::intValue).sum();
    }

    static int array(int[] array) {
        return Arrays.stream(array).sum(); // stream array
    }

    static long text(String s) {
        return s.chars().count(); // stream text
    }

    static Object range() {
        return IntStream.range(0, 3); // stream range
    }

    static Object lines(Path path) throws IOException {
        return Files.lines(path); // stream lines
    }

    static Object reader(BufferedReader reader) {
        return reader.lines(); // stream reader
    }

    static Object reference() {
        Function<List<String>, Stream<String>> f = List::stream; // stream reference
        return f;
    }

    static Object parallel(List<String> list) {
        return list.parallelStream(); // stream parallel
    }

    static Object collector() {
        return Collectors.toList(); // stream collector
    }

    static Object random(Random random) {
        return random.ints(5); // stream random
    }

    static void parameter(Stream<String> stream) {
        stream.forEach(System.out::println); // stream parameter
    }

    static Object builder(Stream.Builder<String> builder) {
        return builder.build(); // stream builder
    }

    static int inALambda(List<List<Integer>> list) {
        Supplier<Integer> f = () -> list.stream().mapToInt(List::size).sum(); // stream inALambda
        return f.get();
    }

    static int inAHelper(List<Integer> list) {
        return list(list);
    }

    static String inTheTextOfAnObject(Object o) {
        return "value " + o;
    }

    @SuppressWarnings("rawtypes")
    static String inTheTextOfAnElement(List values) {
        return "value " + values.get(0);
    }

    static String inTheTextOfAList(List<Object> o) {
        return "value " + o;
    }
}

class CodeStreamText {
    @Override
    public String toString() {
        return IntStream.range(0, 3).mapToObj(i -> "a").collect(Collectors.joining());
    }
}

class CodeNoStreams {
    Stream<String> field;
    List<Stream<String>> list;

    static int mentioned(Stream<String> stream, IntStream numbers) {
        Stream<String> copy = stream;
        return copy == null ? 1 : 0;
    }

    static void collections(List<Integer> list, Map<String, Integer> map) {
        list.forEach(x -> System.out.println(x));
        list.replaceAll(x -> x + 1);
        list.removeIf(x -> x > 2);
        map.computeIfAbsent("a", k -> 1);
        map.forEach((a, b) -> {
        });
    }

    static InputStream otherStreams(PrintStream out) {
        out.println();
        return InputStream.nullInputStream();
    }

    static int[] arrays(int[] array) {
        Arrays.sort(array);
        Arrays.setAll(array, i -> i);
        return array;
    }
}

// ---------------------------------------------------------------- recursion

class CodeRecursion {
    static int direct(int n) {
        return n <= 1 ? 1 : n * direct(n - 1);
    }

    static int overload(String s) {
        return overload(s.toCharArray(), 0);
    }

    private static int overload(char[] c, int i) {
        return i == c.length ? 0 : 1 + overload(c, i + 1);
    }

    static boolean even(int n) {
        return n == 0 || odd(n - 1);
    }

    static boolean odd(int n) {
        return n != 0 && even(n - 1);
    }

    int lambda(int n) {
        IntUnaryOperator f = k -> k <= 0 ? 0 : lambda(k - 1);
        return f.applyAsInt(n);
    }

    int reference(int n) {
        IntUnaryOperator f = this::reference;
        return n <= 0 ? 0 : f.applyAsInt(n - 1);
    }

    int composite(CodeElement first) {
        return first.length();
    }

    int overriddenReference(CodeElement first) {
        ToIntFunction<CodeElement> f = CodeElement::length;
        return f.applyAsInt(first);
    }

    int defaultMethod(CodeCountdown countdown) {
        return countdown.down(3);
    }

    int secondClass(int n) {
        return new CodePartner().back(this, n);
    }

    int anonymousClass(int n) {
        return new IntUnaryOperator() {
            @Override
            public int applyAsInt(int k) {
                return k == 0 ? 0 : applyAsInt(k - 1);
            }
        }.applyAsInt(n);
    }

    int recursiveHelper(int n) {
        return direct(n) + 1;
    }
}

class CodePartner {
    int back(CodeRecursion partner, int n) {
        return n == 0 ? 0 : partner.secondClass(n - 1);
    }
}

interface CodeCountdown {
    default int down(int n) {
        return n == 0 ? 0 : step(n - 1);
    }

    int step(int n);
}

record CodeCountdownImpl(int k) implements CodeCountdown {
    @Override
    public int step(int n) {
        return down(n);
    }
}

abstract class CodeElement {
    abstract int length();

    abstract CodeElement next();
}

class CodeNode extends CodeElement {
    CodeElement next;
    String data;

    @Override
    int length() {
        return 1 + next.length();
    }

    @Override
    CodeElement next() {
        return next;
    }

    @Override
    public String toString() {
        return data + " " + next;
    }

    String fieldText() {
        return next.toString();
    }

    String resultText() {
        return next().toString();
    }

    String castText(Object o) {
        return ((CodeElement) o).toString();
    }

    String variableText() {
        int before = 1;
        CodeElement local = next;
        return before + local.toString();
    }

    String builderText() {
        return new StringBuilder().append(next).toString();
    }

    String newText() {
        return "" + new CodeNode();
    }

    String arrayText(CodeElement[] elements) {
        return elements[0].toString();
    }

    String utilityText() {
        return Objects.toString(next);
    }

    Object textReference() {
        Function<CodeElement, String> f = Object::toString;
        return f;
    }

    String objectText(Object o) {
        return o.toString();
    }

    @SuppressWarnings("rawtypes")
    String rawText(List values) {
        return values.get(0).toString();
    }
}

class CodeEnd extends CodeElement {
    @Override
    int length() {
        return 0;
    }

    @Override
    CodeElement next() {
        return this;
    }

    @Override
    public String toString() {
        return "";
    }
}

class CodeEngine {
    void start() {
    }
}

class CodeSizeBase {
    int size() {
        return 1;
    }
}

class CodeNoRecursion extends CodeSizeBase {
    CodeEngine engine = new CodeEngine();

    int loop(int n) {
        int s = 0;
        for (int i = 0; i < n; i++) {
            s += i;
        }
        return s;
    }

    @Override
    int size() {
        return super.size() + 1;
    }

    void start() {
        engine.start();
    }

    int forwarding(int n) {
        return forwarding(n, 0);
    }

    private int forwarding(int n, int k) {
        return n + k;
    }

    String otherText(CodeNoRecursionText other) {
        return other.toString() + "x";
    }

    String variables(int n) {
        String result = "";
        if (n > 3) {
            CodeNode node = null;
            n += node == null ? 1 : 0;
        }
        else {
            CodeNoRecursionText text = new CodeNoRecursionText();
            result = "" + text;
        }
        return result;
    }

    @Override
    public String toString() {
        return super.toString();
    }
}

class CodeNoRecursionText {
    @Override
    public String toString() {
        return "a";
    }
}

// ---------------------------------------------------------------- recursion through methods of the JDK

class CodeFormatText {
    int value;
    CodeFormatText next;

    @Override
    public String toString() {
        return next == null ? "" + value : String.format("%d -> %s", value, next);
    }
}

class CodeFormattedText {
    int value;
    CodeFormattedText next;

    @Override
    public String toString() {
        return next == null ? "" + value : "%d -> %s".formatted(value, next);
    }
}

class CodePrintfText {
    CodePrintfText next;

    @Override
    public String toString() {
        System.out.printf("%s%n", next);
        return "";
    }
}

class CodeDefaultText {
    int value;
    CodeDefaultText next;

    @Override
    public String toString() {
        return value + Objects.toString(next, "");
    }
}

class CodeInsertText {
    int value;
    CodeInsertText next;

    @Override
    public String toString() {
        return next == null ? "" + value : new StringBuilder(", " + value).insert(0, next).toString();
    }
}

class CodeConditionalText {
    int value;
    CodeConditionalText next;

    @Override
    public String toString() {
        return String.valueOf(next != null ? next : "") + value;
    }
}

class CodeSwitchText {
    CodeSwitchText next;

    @Override
    public String toString() {
        return String.valueOf(switch (hashCode()) {
            case 1 -> "a";
            case 2 -> next;
            default -> throw new IllegalStateException();
        });
    }
}

/** Compilers leave out the cast of an element whose text is needed. */
class CodeTreeText {
    List<CodeTreeText> children = new ArrayList<>();

    @Override
    public String toString() {
        return "a" + children.get(0);
    }
}

class CodeGridText {
    CodeGridText[][] cells;

    @Override
    public String toString() {
        return "a" + cells[1][cells.length - 1];
    }
}

class CodeChildrenText {
    private final List<CodeChildrenText> children = new ArrayList<>();

    List<CodeChildrenText> children() {
        return children;
    }

    @Override
    public String toString() {
        return "a" + children().get(0);
    }
}

class CodeLocalListText {
    CodeLocalListText next;

    @Override
    public String toString() {
        List<CodeLocalListText> all = new ArrayList<>();
        all.add(next);
        return "a" + all.get(0) + Collections.max(new ArrayList<Integer>());
    }
}

class CodeStaticCallText {
    List<CodeStaticCallText> children = new ArrayList<>();

    @Override
    public String toString() {
        return "a" + Collections.min(children, null);
    }
}

/** The type variable has a student class as bound. */
class CodeBoundedText<T extends CodeBoundedText<T>> {
    T next;

    @Override
    public String toString() {
        return "a" + next;
    }
}

/** Calls of {@code Objects.equals} whose first argument lies below other values on the operand stack. */
class CodeOperands {
    static long total;
    static int[] counts = new int[3];
    static long[] sums = new long[3];
    long size;
    int count;
    CodeOperands next;

    static class IntField extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(next, count++);
        }
    }

    static class LongField extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(next, size++);
        }
    }

    static class LongStatic extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(next, total++);
        }
    }

    static class IntElement extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(next, counts[1]++);
        }
    }

    static class LongElement extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(next, sums[1] += 2);
        }
    }

    static class IntAssignment extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(next, counts[0] = count = 3);
        }
    }

    static class Numbers extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            int i = 2;
            return Objects.equals(next, -i * (double) (size << i++) + counts.length + (i > 3 ? 1 : 2));
        }
    }

    static class Arrays extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(next, new Object[] {new int[2], new int[2][3], new String[1], o instanceof String});
        }
    }

    static class Conditions extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(next, o == this || o != null && count < 3 ? "a" : new Object());
        }
    }

    static class Switches extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(next, switch (count) {
                case 1 -> 5;
                case 2 -> 6;
                case 1000 -> throw new IllegalStateException();
                default -> 7;
            });
        }
    }

    static class SparseSwitch extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(count > 2 ? next : null, switch (count) {
                case 1 -> 5;
                case 100000 -> 6;
                default -> 7;
            });
        }
    }

    static class Lambda extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            Function<Object, Object> f = x -> o;
            total++;
            f.apply(o);
            size++;
            Long.valueOf(total).longValue();
            java.lang.Math.max(size, total);
            return Objects.equals(next, f.apply((Supplier<Object>) () -> f));
        }
    }

    static class SwitchResult extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(switch (count) {
                case 1 -> next;
                case 2 -> "a";
                default -> "b";
            }, o);
        }
    }

    static class SparseSwitchResult extends CodeOperands {
        @Override
        public boolean equals(Object o) {
            return Objects.equals(switch (count) {
                case 1 -> "a";
                case 100000 -> next;
                default -> "b";
            }, o);
        }
    }

    static class Box<T> {
        T content;

        T content() {
            return content;
        }
    }

    static class Generics extends CodeOperands {
        List<String> names;
        List<CodeOperands> list;
        Box<CodeOperands> box;
        Box<List<CodeOperands>> lists;

        List<CodeOperands> list() {
            return list;
        }

        boolean ofList(Object o) {
            return Objects.equals(list.get(0), o);
        }

        boolean ofMethod(Object o) {
            return Objects.equals(list().get(0), o);
        }

        boolean ofBox(Object o) {
            return Objects.equals(box.content(), o);
        }

        boolean ofNestedList(Object o) {
            return Objects.equals(lists.content().get(0), o);
        }

        boolean ofStaticCall(Object o) {
            return Objects.equals(Objects.requireNonNull(next), o);
        }

        boolean ofSecondVariable(Object o) {
            if (o == null) {
                List<String> texts = names;
                return texts.isEmpty();
            }
            else {
                List<CodeOperands> all = list;
                return Objects.equals(all.get(0), o);
            }
        }

        boolean ofFirstVariable(Object o) {
            if (o == null) {
                CodeOperands first = next;
                return Objects.equals(first, o);
            }
            else {
                String text = "a";
                return text.isEmpty();
            }
        }

        boolean ofParameter(List<String> texts, List<CodeOperands> all, Object o) {
            return Objects.equals(all.get(0), o);
        }

        boolean ofCastVariable(Runnable task, Object o) {
            return Objects.equals((Supplier<?>) task, o);
        }

        boolean ofText(Object o) {
            return Objects.equals(names.get(0), o);
        }

        @SuppressWarnings("rawtypes")
        boolean ofRawList(List raw, Object o) {
            return Objects.equals(raw.get(0), o);
        }

        @SuppressWarnings("rawtypes")
        boolean ofRawElement(List raw, Object o) {
            return Objects.equals(Objects.requireNonNull(raw.get(0)), o);
        }

        @SuppressWarnings("rawtypes")
        boolean ofCast(List raw, Object o) {
            return Objects.equals((Supplier) raw.get(0), o);
        }

        <T extends Comparable<T>> boolean ofComparable(List<T> values, Object o) {
            Comparable<T> value = values.get(0);
            return Objects.equals((Comparable<?>) values.get(0), value);
        }
    }

    static class NestedArguments extends CodeOperands {
        @Override
        public int hashCode() {
            return Objects.hash(count, new Object[] {"a", "b"}, next);
        }

        @Override
        public boolean equals(Object o) {
            return o == this || Objects.equals(((NestedArguments) o).next, count);
        }
    }
}

interface CodeLink {
}

/** {@code ajc} calls {@code equals} and {@code hashCode} of an interface as methods of {@code Object}. */
class CodeLinkNode implements CodeLink {
    int value;
    CodeLink next;

    @Override
    public boolean equals(Object o) {
        return o instanceof CodeLinkNode n && value == n.value && next.equals(n.next);
    }

    @Override
    public int hashCode() {
        return 31 * value + next.hashCode();
    }
}

class CodeObjectsNode {
    int value;
    CodeObjectsNode next;

    @Override
    public boolean equals(Object o) {
        return o instanceof CodeObjectsNode n && value == n.value && Objects.equals(next, n.next);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value, next);
    }
}

class CodeObjectsHashNode {
    CodeObjectsHashNode next;

    @Override
    public boolean equals(Object o) {
        return this == o;
    }

    @Override
    public int hashCode() {
        return 1 + Objects.hashCode(next);
    }
}

class CodeSupplier implements Supplier<Integer> {
    Supplier<Integer> next;

    @Override
    public Integer get() {
        return next == null ? 0 : 1 + next.get();
    }

    static int anonymousClass(int n) {
        IntUnaryOperator f = new IntUnaryOperator() {
            @Override
            public int applyAsInt(int k) {
                IntUnaryOperator self = this;
                return k == 0 ? 0 : 1 + self.applyAsInt(k - 1);
            }
        };
        return f.applyAsInt(n);
    }
}

/** A list without any recursion: the methods of its elements belong to other classes. */
class CodeGenericList<T> implements Iterable<T> {
    static class Node<T> {
        T value;
        Node<T> next;

        T value() {
            return value;
        }

        @Override
        public String toString() {
            return "[" + value + "]" + String.format("%s", value) + Objects.toString(value, "") + value();
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Node<?> n && value.equals(n.value) && Objects.equals(value, n.value);
        }

        @Override
        public int hashCode() {
            return value.hashCode() + Objects.hash(value) + Objects.hashCode(value);
        }
    }

    Node<T> head;

    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            private Node<T> current = head;

            @Override
            public boolean hasNext() {
                return current != null;
            }

            @Override
            public T next() {
                T value = current.value;
                current = current.next;
                return value;
            }
        };
    }

    boolean contains(T value) {
        for (Node<T> n = head; n != null; n = n.next) {
            if (n.value.equals(value) || Objects.equals(n.value(), value)) {
                return true;
            }
        }
        return false;
    }

    String nodeText() {
        return head.toString();
    }

    boolean nodeEquals() {
        return head.equals(head.next);
    }

    int nodeHash() {
        return head.hashCode();
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        for (T value : this) {
            text.append(value).append(value != null ? value : "");
        }
        Iterator<T> values = iterator();
        while (values.hasNext()) {
            text.append(values.next());
        }
        return text.toString();
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof CodeGenericList<?> other)) {
            return false;
        }
        Iterator<T> mine = iterator();
        Iterator<?> others = other.iterator();
        while (mine.hasNext() && others.hasNext()) {
            if (!mine.next().equals(others.next())) {
                return false;
            }
        }
        return !mine.hasNext() && !others.hasNext();
    }

    @Override
    public int hashCode() {
        int hash = 0;
        for (T value : this) {
            hash = 31 * hash + value.hashCode();
        }
        return hash;
    }
}

/** As {@link CodeGenericList}, with an array, a list of the JDK and elements that can be compared. */
class CodeSortedList<T extends Comparable<T>> implements Comparable<CodeSortedList<T>> {
    T[] array;
    List<T> list = new ArrayList<>();

    @Override
    public String toString() {
        String text = "";
        for (int i = 0; i < array.length; i++) {
            text += array[i] + "," + list.get(i);
        }
        return text;
    }

    @Override
    public int compareTo(CodeSortedList<T> other) {
        for (int i = 0; i < array.length; i++) {
            if (array[i].compareTo(other.array[i]) != 0) {
                return 1;
            }
        }
        return list.get(0).compareTo(other.list.get(0));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CodeSortedList<?> other && list.get(0).equals(other.list.get(0))
                && Objects.requireNonNull(array[0]).equals(o);
    }

    @Override
    public int hashCode() {
        return array[0].hashCode();
    }
}

class CodeObjectList {
    static class Node {
        Object value;
        Node next;

        Object value() {
            return value;
        }

        @Override
        public String toString() {
            Object local = value;
            return "[" + value + local + value() + valueOf(this) + "]";
        }

        static Object valueOf(Node n) {
            return n.value;
        }

        @Override
        public boolean equals(Object o) {
            return Objects.requireNonNull(o) == this;
        }

        @Override
        public int hashCode() {
            return Objects.checkIndex(1, 2);
        }
    }

    Node head;

    @Override
    public String toString() {
        String text = "";
        for (Node n = head; n != null; n = n.next) {
            text += n;
        }
        return text;
    }
}

/** The type of an element is not known, but its method belongs to the student. */
@SuppressWarnings("rawtypes")
class CodeRawList {
    static class Node<T> {
        T value;
        Node next;

        T value() {
            return value;
        }

        @Override
        public String toString() {
            return "a" + value();
        }
    }

    Node head;

    @Override
    public String toString() {
        String text = "";
        for (Node n = head; n != null; n = n.next) {
            text += n.value();
        }
        return text;
    }
}

class CodeListBase extends ArrayList<String> {
}

class CodeOwnList extends CodeListBase {
    @Override
    public boolean add(String s) {
        return super.add(s + "a");
    }
}

class CodeAppender implements Appendable {
    Appendable next;

    @Override
    public Appendable append(char c) throws IOException {
        return next.append(c);
    }

    @Override
    public Appendable append(CharSequence text) {
        return this;
    }

    @Override
    public Appendable append(CharSequence text, int start, int end) {
        return this;
    }
}

/** Compiled without debug information in the test: the types of the variables are not known. */
class CodeVariables {
    CodeVariables next;

    int length() {
        String text = "a";
        return text.length();
    }

    String element() {
        CodeVariables[] all = {next};
        return "a" + all[0];
    }

    @Override
    public String toString() {
        CodeVariables local = next;
        return "a" + local;
    }
}

/** Texts of values whose type is not known. */
class CodeUnknownText {
    String object(Object o) {
        return o.toString();
    }

    String element(Object[] values) {
        return values[0].toString();
    }
}

class CodeTextSource {
    CodeLoopText text() {
        return null;
    }
}

class CodeLoopText {
    @Override
    public String toString() {
        String s = "";
        while (s.length() < 3) { // loop text
            s += "a";
        }
        return s;
    }

    static String variable(String before, CodeLoopText text) {
        return before + text;
    }

    static String severalLines(String before, CodeLoopText text) {
        return Objects.toString(
                text);
    }

    static String newObject() {
        return "text: " + new CodeLoopText();
    }

    static String result(CodeTextSource source) {
        return "text: " + source.text();
    }

    static String cast(Object o) {
        return String.valueOf((CodeLoopText) o);
    }
}

// ---------------------------------------------------------------- other cases

enum CodeEnumWithLoop {
    ONE(1);

    CodeEnumWithLoop(int n) {
        while (n > 0) { // loop enumConstructor
            n--;
        }
    }

    void run(int n, int step) {
        while (n > 0) { // loop enumMethod
            n -= step;
        }
    }
}

class CodeOuter {
    class Inner {
        Inner(int n) {
            while (n > 0) { // loop innerConstructor
                n--;
            }
        }
    }

    static class Nested {
        Nested(CodeOuter outer, Inner inner, int n) {
            while (n > 0) { // loop nestedConstructor
                n--;
            }
        }
    }

    static Object local() {
        class Local {
            Local(int n) {
                while (n > 0) { // loop localConstructor
                    n--;
                }
            }
        }
        return new Local(3);
    }
}

abstract class CodeAbstract {
    abstract int area(int n);

    native int nativeArea(int n);
}

class CodeStaticInitializer {
    static {
        System.setProperty("levenshtein.code.ran", "true");
        while (System.getProperty("levenshtein.code.ran") != null) { // loop staticInitializer
        }
    }

    static int count(int n) {
        while (n > 0) { // loop count
            n--;
        }
        return n;
    }
}
