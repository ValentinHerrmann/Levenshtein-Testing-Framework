package io.github.valentinherrmann.levenshtein.fixtures;

/** Fixtures for attributes that a subclass declares again (#56). */
@SuppressWarnings("unused")
public final class RedeclaredFixtures {

    public RedeclaredFixtures() {
    }

    public static class Storage {
        protected String[] items;
        private int size;
        protected static int total;
        protected Shop favourite;

        public int count() {
            return items.length;
        }
    }

    /** Declares {@code items}, {@code size} and {@code favourite} again. */
    public static class Shop extends Storage {
        private String[] items;
        private int size;
        private Shop favourite;

        public String first() {
            return items[0];
        }

        public int size() {
            return size;
        }
    }

    public static class Corner extends Shop {
    }

    /** Declares attributes again that cannot take the value of the inherited ones. */
    public static class OtherType extends Storage {
        private Object items;
        private static int size;
        private final Shop favourite = null;
    }

    public static class NoSubclass {
        private String[] items;
    }

    public static class Clean extends Storage {
    }

    public static class Leaf extends Clean {
        private String[] items;
    }
}
