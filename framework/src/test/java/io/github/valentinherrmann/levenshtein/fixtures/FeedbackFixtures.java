package io.github.valentinherrmann.levenshtein.fixtures;

/** Fixtures for the structural feedback: closest names and reports (#55). */
@SuppressWarnings("unused")
public final class FeedbackFixtures {

    private FeedbackFixtures() {
    }

    public static class Stock {
        private int count;
        private int countable;
        private String note;
        private String la;

        public double isPrice() {
            return 1;
        }

        public void setPrice(double price) {
        }

        public boolean getOpen() {
            return true;
        }

        public void setOpen(boolean open) {
        }

        public int loadB() {
            return 2;
        }

        public int loadA() {
            Runnable lambda = () -> { }; // a synthetic method
            return 1;
        }
    }

    public static class Texts {
        public void setLimit(String limit) {
        }
    }

    /** Only one of two expected methods with similar names, with another parameter type. */
    public static class Items {
        public void setItem(String item) {
        }
    }

    public static class MaxOnly {
        public void setMaxSpeed(String speed) {
        }
    }

    /** A getter and a setter with a typo, both with another type than the expected double. */
    public static class TypoSetter {
        private String price = "";

        public String getPrice() {
            return price;
        }

        public void setPrise(String price) {
            this.price = price;
        }
    }

    public static class Single {
        private int count;

        public int getMinSpeed() {
            return 0;
        }

        public void setLimit(long limit) {
        }
    }
}
