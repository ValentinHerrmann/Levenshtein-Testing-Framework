package io.github.valentinherrmann.levenshtein.fixtures;

import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Classes standing in for student code in the tests of static mocks. */
public final class StaticFixtures {
    private StaticFixtures() {
    }

    /** A utility class. */
    public static final class Tools {
        public static int logged;

        private Tools() { throw new UnsupportedOperationException(); }

        public static String normalise(String s) { return s.strip().toLowerCase(); }
        public static String normalise(String s, int length) { return s.substring(0, length); }
        public static List<String> normaliseAll(List<String> l) {
            List<String> result = new ArrayList<>();
            for (String s : l) result.add(normalise(s));
            return result;
        }
        public static List<String> viaReference(List<String> l) { return l.stream().map(Tools::normalise).toList(); }
        public static List<String> viaLambda(List<String> l) { return l.stream().map(s -> normalise(s)).toList(); }
        public static String inPool(String s) throws Exception {
            try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
                for (int i = 0; i < 199; i++) pool.submit(() -> normalise(s));
                return pool.submit(() -> normalise(s)).get();
            }
        }
        public static long factorial(int n) { return n < 2 ? 1 : n * factorial(n - 1); }
        public static int endless(int n) { return endless(n + 1) + 1; }
        private static double half(double d, long unused) { return d / 2; }
        public static double callHalf(double d) { return half(d, 1L); }
        public static void log(String s) { logged++; }
        public static int sum(int[] values) { int s = 0; for (int v : values) s += v; return s; }
    }

    /** The student forgot {@code static}. */
    public static class ForgotStatic {
        public String normalise(String s) { return s.strip(); }
        public String twice(String s) { return normalise(s) + normalise(s); }
        public static String suffix() { return "!"; }
        public String shout(String s) { return s + suffix(); }
    }

    public interface Shapes {
        static int area(int a) { return square(a); }
        private static int square(int a) { return a * a; }
    }

    public enum Level {
        LOW, HIGH;
        public static Level parse(String s) { return valueOf(s); }
        public static String valueOf(int i) { return values()[i].name(); }
        public static String values(int i) { return valueOf(i); }
        public static Level valueOf(String s, int shift) { return values()[valueOf(s).ordinal() + shift]; }
        public static Level top() { return HIGH; }
        public static String describe(Level level) {
            return switch (level) { case LOW -> "low"; case HIGH -> "high"; };
        }
    }

    public record Pair(int a, int b) { public static Pair of(int a) { return new Pair(a, a); } }

    public static class ParentTools { public static int one() { return 1; } }
    public static class ChildTools extends ParentTools { public static int two() { return one() + 1; } }

    /** Only for the test of the initialisation: no other test may touch it. */
    public static class Untouched {
        public static final String INITIAL = normalise(" Initial ");
        public static String normalise(String s) { return s.strip().toLowerCase(); }
    }

    /** The student declared other types than expected. */
    public static class OtherTypes {
        public static Object price() { return 1.5; }
        public static String describePrice() { return String.valueOf(price()); }
        public static void flip(Boolean[] flags) { flags[0] = !flags[0]; }
        public static int values() { return 1; }
        public static int length(int[] values) { return values.length; }
        public static void grid(int[][] grid) { }
        public static void take(Object[] values) { }
        public static boolean flipped(boolean first) {
            Boolean[] flags = {first, false};
            flip(flags);
            return flags[0];
        }
    }

    /** For the initialisation of other wrapped classes: no other test may touch these two. */
    public static class Source {
        public static String clean(String s) { return s.strip(); }
    }

    public static class Title {
        public static final String TITLE = Source.clean(" A ");
    }

    /** Uses {@link Source} only through {@link Middle}: no other test may touch these two. */
    public static class Top {
        public static final String TOP = Middle.viaSource();
    }

    public static class Middle {
        public static String viaSource() { return Source.clean(" B "); }
    }

    /** Does not use {@link Source}: no other test may touch it. */
    public static class Input {
        public static final Scanner IN = new Scanner(System.in);
    }

    /** Uses {@link Source} only in a method: no other test may touch it. */
    public static class InputUser {
        public static final Scanner IN = new Scanner(System.in);
        public static String read() { return Source.clean(IN.nextLine()).strip(); }
    }

    public static class Nesting {
        public static final String V = Deep.d();
        static class Deep {
            static String d() { return Source.clean(" n "); }
        }
    }

    public static class Recursing {
        static int value = down(Source.clean("x").length());
        static int down(int i) { return down(i + 1) + 1; }
        public static int one() { return 1; }
    }

    public static class RecursingWhenMocked {
        static int value = down(0);
        static int down(int i) { return down(i + 1) + 1; }
        public static int one() { return 1; }
    }

    public static class BrokenElsewhere {
        static int value = Integer.parseInt(Source.clean(" y "));
        public static int one() { return 1; }
    }

    /** Initialised by its test before any mock: no other test may touch it. */
    public static class FailedBefore {
        static int value = Integer.parseInt("z");
        public static int one() { return 1; }
    }

    public static class FailingAssertion {
        static int value = check();
        static int check() { throw new AssertionError("from the initialiser"); }
        public static int one() { return 1; }
    }

    public static class BrokenInitializer {
        static int value = Integer.parseInt("x");
        public static int one() { return 1; }
    }
}
