package io.github.valentinherrmann.levenshtein.fixtures;

import java.util.Arrays;

/** Student code with more general types, and arrays of a wrapper type instead of the primitive type (#53, #56). */
public final class TypeFixtures {
    private TypeFixtures() {
    }

    public interface Athlete { }
    public static class Player implements Athlete { }
    public static class Forward extends Player { }

    /** Object where Forward is expected, and Object or Number where a number is expected (#53). */
    public static class Defender {
        public final double price;
        public final Object rival;

        public Defender(double price, Object rival) {
            this.price = price;
            this.rival = rival;
        }

        /** The cast fails for anything but a Double. */
        public Defender(Object price) { this(((Double) price).doubleValue(), null); }

        public boolean marks(Object rival) { return this.rival == rival; }
        public double raise(Object percent) { return price + (double) percent; }
        public Object getPrice() { return price; }
        /** Object instead of double: the student casts the result of the own method. */
        public double doublePrice() { return (double) getPrice() * 2; }
    }

    /** More general constructors and methods next to closer ones; the closest one is not declared first. */
    public static class Overloads {
        public final String chosen;

        public Overloads(Object o) { this.chosen = "Object"; }
        public Overloads(Athlete a) { this.chosen = "Athlete"; }
        public Overloads(Player p) { this.chosen = "Player"; }
        public Overloads(Object o, long value) { this.chosen = "Object, long"; }
        public Overloads(Forward f, Integer value) { this.chosen = "Forward, Integer"; }
        public Overloads(Object value, boolean[] flags) { this.chosen = "Object, boolean[]"; }
        public Overloads(int value, Boolean[] flags) { this.chosen = "int, Boolean[]"; }
        public Overloads(long value, String text) { this.chosen = "long, String"; }

        public String transfer(Object o) { return "right name, Object"; }
        public String transfr(Forward f) { return "typo, Forward"; }
        public String flags(Boolean[] flags) { return "right name, Boolean[]"; }
        public String flagz(boolean[] flags) { return "typo, boolean[]"; }
        public String select(Object o) { return "Object"; }
        public String select(Player p) { return "Player"; }
        public String narrow(Forward f) { return "Forward"; }
    }

    /** An inner class: its constructors take the outer instance as hidden first parameter. */
    public static class Team {
        public class Captain {
            public final String chosen;
            public Captain() { this.chosen = "nothing"; }
            public Captain(Object rival) { this.chosen = "Object"; }
        }

        public class Coach {
            public Coach() { }
            public Coach(Integer years) { }
        }

        /** Takes a Team where a subclass of Team is expected: the outer instance must not stand for it. */
        public static class YouthTeam extends Team { }
    }

    /** Boolean[] and Integer[] where boolean[] and int[] are expected (#56). */
    public static class BoxedArrays {
        private Boolean[] flags;
        private Boolean[][] grid;
        private Integer[] numbers = {1, null};
        private long[] wide = {1};

        public BoxedArrays() { }
        public BoxedArrays(Boolean[] flags) { this.flags = flags; }

        public Boolean[] getFlags() { return flags; }
        public void setFlags(Boolean[] flags) { this.flags = flags; }
        public Boolean[] getCopy() { return flags.clone(); }

        public int total(int... values) { return Arrays.stream(values).sum(); }
        public int sum(Integer... values) { return Arrays.stream(values).mapToInt(i -> i).sum(); }
        public void reverse(Integer[] values) {
            for (int i = 0; i < values.length / 2; i++) {
                Integer first = values[i];
                values[i] = values[values.length - 1 - i];
                values[values.length - 1 - i] = first;
            }
        }
        public int length(int[] values) { return values.length; }
        public void zeroDeep(Integer[][][][] values) { values[0][0][0][0] = 0; }
        public void clear(Integer[] values) { Arrays.fill(values, null); }
        public void clearAndFail(Integer[] values) {
            clear(values);
            throw new IllegalStateException("cleared");
        }
        /** Whether both parameters are the same array; the first one is changed. */
        public boolean fillFirst(Integer[] first, Integer[] second) {
            first[0] = 9;
            return first == second;
        }
        public void raiseLast(Integer[] first, Integer[] second, Integer[] third) {
            second[0]++;
            third[0]++;
        }
        /** Each parameter is changed at another index. */
        public void fillBoth(Integer[] first, int[] second) {
            first[0] = 8;
            second[1] = 9;
        }
        public void zeroAndFail(Integer[] values) {
            Arrays.fill(values, 0);
            throw new IllegalStateException("zeroed");
        }
        public Boolean[][] invert(Boolean[][] grid) {
            for (Boolean[] row : grid) {
                for (int i = 0; i < row.length; i++) {
                    row[i] = !row[i];
                }
            }
            return grid;
        }
        public int reversedFirst(Integer[] values) {
            reverse(values);
            return values[0];
        }
    }

    /** The opposite direction: boolean[] where Boolean[] is expected. */
    public static class PrimitiveArrays {
        private boolean[] flags = {true};

        public boolean[] getFlags() { return flags; }
        public void setFlags(boolean[] flags) { this.flags = flags; }
    }

    /** Boolean[] as attribute, but boolean[] in getter and setter. */
    public static class MixedArrays {
        private Boolean[] flags;

        public boolean[] getFlags() {
            if (flags == null) {
                return null;
            }
            boolean[] result = new boolean[flags.length];
            for (int i = 0; i < flags.length; i++) {
                result[i] = flags[i];
            }
            return result;
        }
        public void setFlags(boolean[] flags) {
            this.flags = new Boolean[flags.length];
            for (int i = 0; i < flags.length; i++) {
                this.flags[i] = flags[i];
            }
        }
    }

    /** Only the first of getMinSpeed(int[]) and getMaxSpeed(int[]) exists, with an array of the wrapper type. */
    public static class Speeds {
        public int getMinSpeed(Integer[] speeds) { return speeds[0]; }
        public int getMinSpeed(long speed) { return (int) speed; }
    }

    /** Object where StringBuilder is expected; the second setter changes the text it gets. */
    public static class GeneralText {
        private Object text;

        public Object getText() { return text; }
        public void setText(Object text) { this.text = text; }
        public void setLoudText(Object text) { this.text = ((StringBuilder) text).append('!'); }
    }

    /** A constructor that changes the array, in a concrete and in an abstract class. */
    public static class Sorted {
        public Sorted(Integer[] values) {
            Arrays.sort(values);
            if (values.length == 1) {
                values[0] = null;
            }
            if (values.length == 0) {
                throw new IllegalArgumentException("empty");
            }
        }
    }

    public abstract static class AbstractSorted {
        protected AbstractSorted(Integer[] values) { Arrays.sort(values); }
    }

    /** Object where double is expected, for getter and setter. */
    public static class GeneralPrice {
        private Object price = 0.0;

        public Object getPrice() { return price; }
        public void setNothing(Object price) { }
        public void setPrice(Object price) { this.price = (double) price; }
    }
}
