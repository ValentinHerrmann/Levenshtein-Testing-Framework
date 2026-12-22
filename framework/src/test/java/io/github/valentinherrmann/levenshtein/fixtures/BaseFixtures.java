package io.github.valentinherrmann.levenshtein.fixtures;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;

/** Classes standing in for student code in the tests of the base classes (Utils, wrappers, getter/setter test). */
public final class BaseFixtures {
    private BaseFixtures() {
    }

    /** Fields with all kinds of modifiers, for the modifier grading. */
    public static class Modifiers {
        int packagePrivate;
        public int publicField;
        protected int protectedField;
        private int privateField;
        public static int staticField;
        public final int finalField = 1;
        private String text = "start";
        private Object box;

        public String describe() { return text; }
    }

    /** Interface constants are implicitly {@code public static final}. */
    public interface Constants {
        int LIMIT = 10;
    }

    /** Static attributes of this class can be read and written without an instance. */
    public static class NotInstantiable {
        private static int counter = 5;
        private int value;

        public NotInstantiable() {
            throw new IllegalStateException("must not be instantiated");
        }
    }

    /** An inner class: its reference to the enclosing instance is a synthetic field ({@code this$0}). */
    public class Inner {
        public int outerHash() {
            return BaseFixtures.this.hashCode();
        }
    }

    /** Several similar attribute names, for claiming. */
    public static class Similar {
        private int counter;
        private int countr;
    }

    /** Getters and setters whose types deviate from the expected ones or that misbehave. */
    public static class GettersSetters {
        /** The values passed to the recording setters, in order. */
        public static final List<Object> SET = new ArrayList<>();

        // expected int: the field is a float, getter and setter use char
        private float level;
        public char getLevel() { return (char) level; }
        public void setLevel(char level) { SET.add(level); this.level = level; }

        // expected Integer: the student uses Long throughout
        private Long total;
        public Long getTotal() { return total; }
        public void setTotal(Long total) { SET.add(total); this.total = total; }

        // expected int: only the getter deviates (char)
        private int code;
        public char getCode() { return (char) code; }
        public void setCode(int code) { this.code = code; }

        // expected int: only the setter deviates (char)
        private int key;
        public int getKey() { return key; }
        public void setKey(char key) { this.key = key; }

        // expected Integer: only the field is primitive
        private int count;
        public Integer getCount() { return count; }
        public void setCount(Integer count) { this.count = count; }

        // expected Integer: only the getter is primitive
        private Integer amount = 0;
        public int getAmount() { return amount; }
        public void setAmount(Integer amount) { this.amount = amount; }

        // expected Integer: only the setter is primitive
        private Integer number = 0;
        public Integer getNumber() { return number; }
        public void setNumber(int number) { this.number = number; }

        // the setter always throws
        private int broken;
        public int getBroken() { return broken; }
        public void setBroken(int broken) { throw new IllegalStateException("nope"); }

        // the setter rejects negative values with an assertion of the student
        private int checked = 1;
        public int getChecked() { return checked; }
        public void setChecked(int checked) { if (checked < 0) throw new AssertionError("no negatives"); this.checked = checked; }

        // the getter always throws
        private int fragile = 3;
        public int getFragile() { throw new UnsupportedOperationException("later"); }
        public void setFragile(int fragile) { this.fragile = fragile; }

        // the setter stores every value, but throws for negative ones
        private int positive = 1;
        public int getPositive() { return positive; }
        public void setPositive(int positive) {
            this.positive = positive;
            if (positive < 0) {
                throw new IllegalArgumentException("negative");
            }
        }

        // the getter's name deviates and it is hard-coded
        private int size = 7;
        public int getSizee() { return 42; }

        // the getter is wrong for every value and recurses endlessly for 42 and 1
        private int deep;
        public int getDeep() { if (deep == 42 || deep == 1) throw new StackOverflowError("deep " + deep); return deep + 1; }

        // a final attribute with a wrong getter
        private final int limit = 5;
        public int getLimit() { return 6; }

        // a correct char getter and setter
        private char initial = 'a';
        public char getInitial() { return initial; }
        public void setInitial(char initial) { this.initial = initial; }

        // a correct double getter and setter
        private double price;
        public double getPrice() { return price; }
        public void setPrice(double price) { this.price = price; }

        // a correct int getter and setter
        private int plain;
        public int getPlain() { return plain; }
        public void setPlain(int plain) { this.plain = plain; }

        // the setter rejects negative values with an assertion of the student in another thread
        private int pooled = 1;
        public int getPooled() { return pooled; }
        public void setPooled(int pooled) {
            if (pooled < 0) throw new CompletionException(new AssertionError("no negatives"));
            this.pooled = pooled;
        }

        // the getter does something Ares forbids in another thread
        private int sandboxed;
        public int getSandboxed() { throw new CompletionException(new SecurityException("forbidden by the sandbox")); }

        // getter and setter copy the text
        private StringBuilder motto = new StringBuilder("start");
        public StringBuilder getMotto() { return new StringBuilder(motto); }
        public void setMotto(StringBuilder motto) { this.motto = new StringBuilder(motto); }

        // the getter is hard-coded
        private StringBuilder banner = new StringBuilder();
        public StringBuilder getBanner() { return new StringBuilder(); }

        // the setter changes the text in place and does not check it
        private StringBuilder refrain = new StringBuilder("start");
        public StringBuilder getRefrain() { return refrain; }
        public void setRefrain(StringBuilder refrain) { this.refrain.setLength(0); this.refrain.append(refrain); }

        // the setter keeps the old text for an empty one
        private StringBuilder chorus = new StringBuilder("start");
        public StringBuilder getChorus() { return chorus; }
        public void setChorus(StringBuilder chorus) { if (!chorus.isEmpty()) this.chorus = chorus; }

        // the setter does not check the text, which is empty at the start
        private StringBuilder anthem = new StringBuilder();
        public StringBuilder getAnthem() { return anthem; }
        public void setAnthem(StringBuilder anthem) { this.anthem = anthem; }

        // the setter stores the text as a String
        private CharSequence verse = "start";
        public CharSequence getVerse() { return verse; }
        public void setVerse(CharSequence verse) { this.verse = verse.toString(); }

        // the setter changes the text it gets
        private StringBuilder chant = new StringBuilder("start");
        public StringBuilder getChant() { return chant; }
        public void setChant(StringBuilder chant) { chant.append("!"); this.chant = chant; }

        // the same with a StringBuffer
        private StringBuffer hymn = new StringBuffer("start");
        public StringBuffer getHymn() { return hymn; }
        public void setHymn(StringBuffer hymn) { hymn.append("!"); this.hymn = hymn; }

        // the getter changes the text
        private StringBuilder jingle = new StringBuilder("start");
        public StringBuilder getJingle() { return jingle.append("!"); }

        // the same with an attribute that cannot be set
        private final StringBuilder echo = new StringBuilder("start");
        public StringBuilder getEcho() { return echo.append("!"); }

        // the setter stores the first text and writes later ones into it
        private StringBuilder ballad;
        public StringBuilder getBallad() { return ballad; }
        public void setBallad(StringBuilder ballad) {
            if (this.ballad == null) this.ballad = ballad;
            else { this.ballad.setLength(0); this.ballad.append(ballad); }
        }

        // the setter always writes into the same text
        private static StringBuilder slogan = new StringBuilder("start");
        public static StringBuilder getSlogan() { return slogan; }
        public static void setSlogan(StringBuilder text) { slogan.setLength(0); slogan.append(text); }

        // the setter stores a valid text, but writes an empty one into the old text
        private StringBuilder sonnet = new StringBuilder("start");
        public StringBuilder getSonnet() { return sonnet; }
        public void setSonnet(StringBuilder sonnet) {
            if (sonnet.isEmpty()) this.sonnet.setLength(0);
            else this.sonnet = sonnet;
        }

        // the setter keeps the old text for an empty one, the getter returns a copy
        private StringBuilder psalm = new StringBuilder("start");
        public StringBuilder getPsalm() { return new StringBuilder(psalm); }
        public void setPsalm(StringBuilder psalm) { if (!psalm.isEmpty()) this.psalm = psalm; }

        // the setter does something Ares forbids for a negative value, in the same or in another thread
        private int guarded = 1;
        public void setGuarded(int guarded) {
            if (guarded < 0) throw new SecurityException("forbidden by the sandbox");
            this.guarded = guarded;
        }
        private int fenced = 1;
        public void setFenced(int fenced) {
            if (fenced < 0) throw new CompletionException(new SecurityException("forbidden by the sandbox"));
            this.fenced = fenced;
        }

        // a label that must not be null
        private String label = "start";
        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = java.util.Objects.requireNonNull(label); }
    }

    /** An enum with more constants than generated sample values. */
    public enum Weekday { MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY }

    /** An enum without constants. */
    public enum Empty { }
}
