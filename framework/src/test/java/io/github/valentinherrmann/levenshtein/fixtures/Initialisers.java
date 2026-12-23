package io.github.valentinherrmann.levenshtein.fixtures;

import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Source;

import java.util.function.Function;
import java.util.function.Supplier;

/** Shapes of static initialisers that call {@link Source#clean}: each is initialised by one test only. */
public class Initialisers {

    public static class Field { public static final String V = Source.clean(" a "); }

    public enum Constant {
        A;
        public final String value = Source.clean(" a ");
    }

    public record Data(String a) {
        public static final Data V = new Data(" a ");
        public Data {
            a = Source.clean(a);
        }
    }

    public static class Singleton {
        public static final Singleton INSTANCE = new Singleton();
        public final String value = Source.clean(" a ");
    }

    public static class Lambda {
        static final Supplier<String> S = () -> Source.clean(" a ");
        public static final String V = S.get();
    }

    public static class Reference {
        static final Function<String, String> F = Source::clean;
        public static final String V = F.apply(" a ");
    }

    public interface Constants { String V = Source.clean(" a "); }

    public static class Parent {
        static final String P = Source.clean(" a ");
        public static String inherited() { return P; }
    }

    public static class Child extends Parent { public static String own = Source.clean(" a "); }

    public static class Nested {
        public static final String V = Deep.d();
        static class Deep {
            static String d() { return Source.clean(" a "); }
        }
    }

    public static class Local {
        public static final String V;
        static {
            class Here {
                String d() { return Source.clean(" a "); }
            }
            V = new Here().d();
        }
    }

    public static class Anonymous {
        public static final String V = new Object() {
            @Override
            public String toString() { return Source.clean(" a "); }
        }.toString();
    }

    public static class Holder {
        private static class Value { static final String V = Source.clean(" a "); }
        public static String get() { return Value.V; }
    }

    public static class ThroughHelpers {
        public static final String V = first();
        static String first() { return second(); }
        static String second() { return Source.clean(" a "); }
    }

    /** Defined anew by each use. */
    public static class Fresh { public static final String V = Source.clean(" a "); }
}
