package io.github.valentinherrmann.levenshtein.fixtures;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Student classes for the checks of what a constructor passes to {@code super(...)}. The tests read them as compiled by
 * {@code javac} and by {@code ajc}, so this file uses only the JDK. A comment {@code // line name} marks an
 * expected line.
 */
public class SuperFixtures {

    /** Its constructors do nothing: which one a subclass calls is all that matters. */
    static class Base {
        Base() {
        }

        Base(boolean value) {
        }

        Base(Boolean value) {
        }

        Base(byte value) {
        }

        Base(Byte value) {
        }

        Base(char value) {
        }

        Base(Character value) {
        }

        Base(short value) {
        }

        Base(Short value) {
        }

        Base(int value) {
        }

        Base(Integer value) {
        }

        Base(long value) {
        }

        Base(Long value) {
        }

        Base(float value) {
        }

        Base(Float value) {
        }

        Base(double value) {
        }

        Base(Double value) {
        }

        Base(Object value) {
        }

        Base(String value) {
        }

        Base(int[] values) {
        }

        Base(List<String> values) {
        }

        Base(String first, String second) {
        }

        Base(String first, int second) {
        }

        Base(int first, String second) {
        }

        Base(int first, int second) {
        }

        Base(int first, int second, int third) {
        }

        Base(double first, String second) {
        }

        Base(String first, int second, String third) {
        }

        Base(String first, String second, String third) {
        }
    }

    static class Passed extends Base {
        Passed(String text) {
            super(text); // line Passed
        }
    }

    static class WithConstant extends Base {
        WithConstant(String text) {
            super(text, 5);
        }
    }

    static class LocalCopy extends Base {
        LocalCopy(String text) {
            var copy = text;
            super(copy);
        }
    }

    static class Checked extends Base {
        Checked(String text) {
            if (text == null) {
                throw new IllegalArgumentException("text is missing");
            }
            super(text);
        }
    }

    static class OnlyRead extends Base {
        OnlyRead(String text) {
            int length = text.length();
            System.out.println(length + text);
            super(text);
        }
    }

    static class NotNull extends Base {
        NotNull(String text) {
            super(Objects.requireNonNull(text));
        }
    }

    static class NotNullWithMessage extends Base {
        NotNullWithMessage(String text) {
            super(Objects.requireNonNull(text, "text"));
        }
    }

    static class NotNullWithSupplier extends Base {
        NotNullWithSupplier(String text) {
            super(Objects.requireNonNull(text, () -> "text"));
        }
    }

    static class MoreGeneralAndBack extends Base {
        MoreGeneralAndBack(String text) {
            Object general = text;
            super((String) general);
        }
    }

    static class MoreGeneral extends Base {
        MoreGeneral(String text) {
            super((Object) text);
        }
    }

    static class ReadInLoop extends Base {
        ReadInLoop(String text) {
            for (int i = 0; i < 3; i++) {
                System.out.println(text);
            }
            super(text);
        }
    }

    static class CopiesInLoop extends Base {
        CopiesInLoop(String text, int times) {
            String first = text;
            String second = text;
            for (int i = 0; i < times; i++) {
                String swap = first;
                first = second;
                second = swap;
            }
            super(first);
        }
    }

    static class SameOnBothPaths extends Base {
        SameOnBothPaths(String text, boolean upper) {
            super(upper ? text : text);
        }
    }

    static class ArrayChanged extends Base {
        ArrayChanged(int[] values) {
            values[0] = 1;
            super(values);
        }
    }

    static class IgnoredFailure extends Base {
        IgnoredFailure(String text) {
            try {
                Integer.parseInt(text);
            }
            catch (NumberFormatException e) {
                System.out.println("no number");
            }
            super(text);
        }
    }

    static class Boxing extends Base {
        Boxing(boolean value) {
            super((Boolean) value);
        }

        Boxing(byte value) {
            super((Byte) value);
        }

        Boxing(char value) {
            super((Character) value);
        }

        Boxing(short value) {
            super((Short) value);
        }

        Boxing(int value) {
            super((Integer) value);
        }

        Boxing(long value) {
            super((Long) value);
        }

        Boxing(float value) {
            super((Float) value);
        }

        Boxing(double value) {
            super((Double) value);
        }
    }

    static class Unboxing extends Base {
        Unboxing(Boolean value) {
            super((boolean) value);
        }

        Unboxing(Byte value) {
            super((byte) value);
        }

        Unboxing(Character value) {
            super((char) value);
        }

        Unboxing(Short value) {
            super((short) value);
        }

        Unboxing(Integer value) {
            super((int) value);
        }

        Unboxing(Long value) {
            super((long) value);
        }

        Unboxing(Float value) {
            super((float) value);
        }

        Unboxing(Double value) {
            super((double) value);
        }
    }

    static class Implicit extends Base {
        Implicit(int value) {
            super((double) value);
        }

        Implicit(long value) {
            super((float) value);
        }

        Implicit(float value) {
            super((double) value);
        }

        Implicit(short value) {
            super((float) value);
        }

        Implicit(char value) {
            super((long) value);
        }

        Implicit(byte value) {
            super((int) value);
        }

        Implicit(Long value) {
            super((double) value);
        }
    }

    static class Narrowed extends Base {
        Narrowed(long number) {
            super((int) number); // line Narrowed
        }
    }

    static class Cloned extends Base {
        Cloned(int[] values) {
            super(values.clone());
        }
    }

    static class Trimmed extends Base {
        Trimmed(String text) {
            super(text.trim());
        }
    }

    static class PlusOne extends Base {
        PlusOne(int number) {
            super(number + 1);
        }
    }

    static class Joined extends Base {
        Joined(String text) {
            super("" + text);
        }
    }

    static class Copied extends Base {
        Copied(List<String> values) {
            super(new ArrayList<>(values));
        }
    }

    static class CopiedInLoop extends Base {
        CopiedInLoop(List<String> values) {
            List<String> copy = new ArrayList<>();
            for (String value : values) {
                copy.add(value);
            }
            super(copy);
        }
    }

    static class OwnHelper extends Base {
        OwnHelper(int number) {
            super(check(number));
        }

        private static int check(int number) {
            return number;
        }
    }

    static class Corrected extends Base {
        Corrected(int number) {
            if (number < 0) {
                number = 0;
            }
            super(number);
        }
    }

    static class Conditional extends Base {
        Conditional(int number) {
            super(number < 0 ? 0 : number);
        }
    }

    static class OnlyCompared extends Base {
        OnlyCompared(int number) {
            super(number > 0 ? 1 : 2);
        }
    }

    static class OtherCondition extends Base {
        OtherCondition(int number, boolean valid) {
            super(valid ? number : 0);
        }
    }

    static class AssignedUnderACondition extends Base {
        AssignedUnderACondition(String text, boolean valid) {
            String chosen = null;
            if (valid) {
                chosen = text;
            }
            super(chosen);
        }
    }

    static class Incremented extends Base {
        Incremented(int number) {
            number++;
            super(number);
        }
    }

    static class CopyIncremented extends Base {
        CopyIncremented(int number) {
            int copy = number;
            copy++;
            super(copy);
        }
    }

    static class Parsed extends Base {
        Parsed(String text) {
            int number;
            try {
                number = Integer.parseInt(text);
            }
            catch (NumberFormatException e) {
                number = 0;
            }
            super(number);
        }
    }

    static class ParsedInSwitch extends Base {
        ParsedInSwitch(String text) {
            super("a", switch (text.length()) {
                case 0 -> 0;
                default -> {
                    try {
                        yield Integer.parseInt(text);
                    }
                    catch (NumberFormatException e) {
                        yield 1;
                    }
                }
            });
        }
    }

    static class LoopInSwitch extends Base {
        LoopInSwitch(int number) {
            super("a", switch (number) {
                case 0 -> 0;
                default -> {
                    int n = number;
                    while (n > 9) {
                        if (n == 42) {
                            yield 5;
                        }
                        n /= 10;
                    }
                    yield n;
                }
            });
        }
    }

    static class Patterns extends Base {
        Patterns(Object value) {
            super(switch (value) {
                case Integer i when i > 5 -> "large";
                case Integer i when i > 2 -> "medium";
                case String s -> s;
                default -> "other";
            });
        }
    }

    static class Wide extends Base {
        Wide(long number) {
            long copy = number;
            copy += number * 2;
            super(copy);
        }
    }

    static class WideDouble extends Base {
        WideDouble(double number) {
            super(number / 2.5 - -number);
        }
    }

    static class Element extends Base {
        Element(int[] values) {
            super(values[0]);
        }
    }

    static class InstanceOf extends Base {
        InstanceOf(Object value) {
            super(value instanceof String);
        }
    }

    static class InNewArray extends Base {
        InNewArray(int number) {
            super(new int[] {number});
        }
    }

    static class InHelperArray extends Base {
        InHelperArray(int number) {
            int[] helper = new int[1];
            helper[0] = number;
            super(helper);
        }
    }

    static class ArraySize extends Base {
        ArraySize(int number) {
            super(new int[number]);
        }
    }

    static class InSupplier extends Base {
        InSupplier(String text) {
            Supplier<String> supplier = () -> text;
            super(supplier.get());
        }
    }

    static class UsedInCheckOnly extends Base {
        UsedInCheckOnly(int[] values) {
            if (values == null) {
                throw new IllegalArgumentException();
            }
            super(new int[3]);
        }
    }

    static class InStaticField extends Base {
        static String last;

        InStaticField(String text) {
            last = text;
            super(last);
        }
    }

    static class ParsedLong extends Base {
        ParsedLong(String text) {
            super(Long.valueOf(text));
        }
    }

    static class OtherUnboxing extends Base {
        OtherUnboxing(Integer number) {
            super(number.byteValue());
        }
    }

    static class OtherNumber extends Base {
        OtherNumber(Integer number) {
            super(Integer.valueOf(number.toString()));
        }
    }

    static class OwnValueOf extends Base {
        OwnValueOf(String text) {
            super(valueOf(text));
        }

        static String valueOf(String text) {
            return text;
        }
    }

    static class OwnValueOfWithoutParameter extends Base {
        static int length;

        OwnValueOfWithoutParameter(String text) {
            length = text.length();
            super(valueOf());
        }

        static int valueOf() {
            return length;
        }
    }

    static class OwnRequireNonNull extends Base {
        OwnRequireNonNull(String text) {
            super(requireNonNull(text));
        }

        private static String requireNonNull(String text) {
            return text;
        }
    }

    static class WithDefault extends Base {
        WithDefault(String text) {
            super(Objects.requireNonNullElse(text, "a"));
        }
    }

    static class Reversed extends Base {
        Reversed(int number) {
            super(Integer.reverse(number));
        }
    }

    static class ComparedTo extends Base {
        ComparedTo(Integer number) {
            super(number.compareTo(3));
        }
    }

    static class FieldOfParameter extends Base {
        int value;

        FieldOfParameter(FieldOfParameter other) {
            super(other.value);
        }
    }

    static class OtherStaticField extends Base {
        static final int[] DEFAULT = {1};
        static int[] last;

        OtherStaticField(int[] values) {
            last = values;
            super(DEFAULT); // line OtherStaticField
        }
    }

    static class NotNullOnly extends Base {
        NotNullOnly(int[] values) {
            Objects.requireNonNull(values);
            super(new int[3]); // line NotNullOnly
        }
    }

    static class InOneBranch extends Base {
        InOneBranch(String text) {
            String shown = "a";
            if (System.nanoTime() > 5) {
                shown = text;
            }
            else {
                System.out.println(shown);
            }
            super(new int[3]); // line InOneBranch
        }
    }

    static class AroundTry extends Base {
        AroundTry(String text) {
            String shown = text;
            shown = "a";
            try {
                Integer.parseInt("1");
                shown = text;
            }
            catch (NumberFormatException e) {
                System.out.println(shown);
            }
            shown = "b";
            System.out.println(shown);
            shown = text;
            super(new int[3]); // line AroundTry
        }
    }

    static class Overwritten extends Base {
        Overwritten(int number) {
            number = 5;
            super(number); // line Overwritten
        }
    }

    static class Five extends Base {
        Five(int number) {
            super(5); // line Five
        }
    }

    static class Null extends Base {
        Null(String text) {
            super((String) null); // line Null
        }
    }

    static class True extends Base {
        True(boolean flag) {
            super(true); // line True
        }
    }

    static class False extends Base {
        False(Boolean flag) {
            super((Boolean) false); // line False
        }
    }

    static class Letter extends Base {
        Letter(char letter) {
            super('x'); // line Letter
        }
    }

    static class BoxedLetter extends Base {
        BoxedLetter(Character letter) {
            super((Character) 'x'); // line BoxedLetter
        }
    }

    static class Text extends Base {
        Text(String text) {
            super("a"); // line Text
        }
    }

    static class Price extends Base {
        Price(double price) {
            super(1.5); // line Price
        }
    }

    static class Large extends Base {
        Large(long number) {
            super(5L); // line Large
        }
    }

    static class ClassName extends Base {
        ClassName(Object value) {
            super((Object) String.class); // line ClassName
        }
    }

    static class NewArray extends Base {
        NewArray(int[] values) {
            super(new int[3]); // line NewArray
        }
    }

    static class Constant extends Base {
        static final int[] DEFAULT = {1};

        Constant(int[] values) {
            super(DEFAULT); // line Constant
        }
    }

    static class Nothing extends Base {
        Nothing(String text) {
            super(); // line Nothing
        }
    }

    static class Implied extends Base {
        Implied(String text) {
            System.out.println("text"); // line Implied
        }
    }

    static class NoSuperclass {
        private final String text;

        NoSuperclass(String text) {
            this.text = text; // the implicit call has the line of the constructor
        }
    }

    static class UsedAfterwards extends Base {
        int length;

        UsedAfterwards(String text) {
            super(new int[3]); // line UsedAfterwards
            length = text.length();
        }
    }

    static class AlwaysThrows extends Base {
        AlwaysThrows(String text) {
            if (true) {
                throw new IllegalStateException(text);
            }
            super(text);
        }
    }

    static class SameConstant extends Base {
        SameConstant(boolean flag) {
            int number = flag ? 1 : 1;
            super(number); // line SameConstant
        }
    }

    static class OtherConstant extends Base {
        OtherConstant(boolean flag) {
            int number = flag ? 1 : 2;
            super(number);
        }
    }

    static class NewObjectOfTheSuperclass extends Base {
        NewObjectOfTheSuperclass(String text, int number) {
            super((Object) new Base(number)); // line NewObjectOfTheSuperclass
        }
    }

    static class NewObjectAndParameter extends Base {
        NewObjectAndParameter(String text, int number) {
            new Base(1);
            super(new Base(number) == null ? "a" : "b", number);
        }
    }

    static class FurtherArguments extends Base {
        FurtherArguments(String text, String other) {
            super(text, 5, other.trim());
        }
    }

    static class Swapped extends Base {
        Swapped(String first, String second) {
            super(second, first); // line Swapped
        }
    }

    static class OtherOrder extends Base {
        OtherOrder(int number, String text) {
            super(text, number);
        }
    }

    static class Around extends Base {
        Around(String text, int number) {
            super(text, number, text);
        }
    }

    static class BothOrders extends Base {
        BothOrders(String first, String second) {
            super(first, second, first);
        }
    }

    static class SwappedAndComputed extends Base {
        SwappedAndComputed(String first, String second) {
            super(second, first, first + second); // line SwappedAndComputed
        }
    }

    static class Square extends Base {
        Square(int side) {
            super(side, side);
        }
    }

    static class Half extends Base {
        Half(int side) {
            super(side, 1); // line Half
        }
    }

    static class SideAndDouble extends Base {
        SideAndDouble(int side) {
            super(side, side * 2);
        }
    }

    static class Numbers extends Base {
        Numbers(long first, String text, double last) {
            super(last, text); // line Numbers
        }
    }

    static class Delegating extends Base {
        Delegating(String text, int number) {
            super(text, number);
        }

        Delegating(String text) {
            this(text, 5); // line Delegating
        }

        Delegating(String text, char mark) {
            this(text.trim(), 5); // line DelegatingTrimmed
        }

        Delegating(String text, long mark) {
            this(text, 'c'); // line DelegatingTwice
        }

        Delegating(int number, String text) {
            this(text, number);
        }

        Delegating(String text, boolean flag) {
            this(flag ? text : "a", 5);
        }

        Delegating(String text, int first, int second) {
            this(text, second); // line DelegatingToOther
        }
    }

    static class DelegatingAndCorrecting extends Base {
        DelegatingAndCorrecting(String text, int number) {
            super(number < 0 ? "a" : text);
        }

        DelegatingAndCorrecting(int number, String text) {
            this(text, number);
        }

        DelegatingAndCorrecting(String text) {
            this(text, 5);
        }

        DelegatingAndCorrecting(int number) {
            this("b", number);
        }
    }

    static class DelegatingSwapped extends Base {
        DelegatingSwapped(String first, String second) {
            super(second, first);
        }

        DelegatingSwapped(String first, String second, int number) {
            this(second, first);
        }

        DelegatingSwapped(String first, String second, long number) {
            this(first, second); // line DelegatingSwapped
        }
    }

    static class Deviating extends Base {
        Deviating(Integer number, String text) {
            super(text, number);
        }
    }

    /** The student left out {@code static}. */
    class Inner extends Base {
        Inner(String text, int number) {
            super(text, 5); // line Inner
        }
    }

    class InnerBase {
        InnerBase(String text) {
        }
    }

    class InnerOfInner extends InnerBase {
        InnerOfInner(String text, int number) {
            super(text); // line InnerOfInner
        }
    }

    static class Broken {
        static {
            System.setProperty("levenshtein.superCall.run", "Broken");
        }

        Broken(String text) {
            System.setProperty("levenshtein.superCall.run", "constructor");
            throw new IllegalStateException("broken");
        }
    }

    static class BelowBroken extends Broken {
        static {
            System.setProperty("levenshtein.superCall.run", "BelowBroken");
        }

        BelowBroken(String text) {
            super(text);
        }
    }
}
