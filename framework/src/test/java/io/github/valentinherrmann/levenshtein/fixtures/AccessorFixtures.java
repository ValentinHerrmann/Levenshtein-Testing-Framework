package io.github.valentinherrmann.levenshtein.fixtures;

/** Fixtures for getters and setters with another name (#56). */
@SuppressWarnings("unused")
public final class AccessorFixtures {

    private AccessorFixtures() {
    }

    /** All correct, only the names differ. */
    public static class Renamed {
        private double price;
        private boolean open;
        private String name = "n";
        private String town = "t";

        public double isPrice() {
            return price;
        }

        public void price(double price) {
            this.price = price;
        }

        public boolean getOpen() {
            return open;
        }

        public void setOpen(boolean open) {
            this.open = open;
        }

        public String name() {
            return name;
        }

        public String town() {
            return town;
        }

        public float rate() {
            return 1;
        }

        public double twice() {
            return 2 * isPrice();
        }
    }

    public static class Ambiguous {
        public double isPrice() {
            return 1;
        }

        public double price() {
            return 1;
        }

        public Ambiguous size(int size) {
            return this;
        }

        public void size(Integer size) {
        }
    }

    /** Methods that are no getter or setter of the expected ones. */
    public static class NoAccessors {
        public int sue() {
            return 0;
        }

        public double price(int factor) {
            return factor;
        }

        public void price() {
        }

        public double cost(double cost) {
            return cost;
        }

        public int away() {
            return 0;
        }
    }

    public static class Closer {
        public double getPrize() {
            return 1;
        }

        public double isPrice() {
            return 2;
        }
    }

    public static class LowerCase {
        public int getx() {
            return 0;
        }

        public void setx(int x) {
        }
    }

    public static class Static {
        public static double price() {
            return 1;
        }
    }

    /** Consistently another type under the expected names, plus a method with a common name of the setter. */
    public static class WrongTypeAndExtraMethod {
        private String price = "";

        public String getPrice() {
            return price;
        }

        public void setPrice(String price) {
            this.price = price;
        }

        public void price(double price) {
        }
    }

    /** Consistently another type and other names: two mistakes. */
    public static class WrongTypeAndName {
        private String price = "";

        public String isPrice() {
            return price;
        }

        public void price(String price) {
            this.price = price;
        }
    }
}
