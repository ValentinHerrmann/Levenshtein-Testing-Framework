package io.github.valentinherrmann.example.vehicles;

import java.util.List;

/**
 * Utility class for the prices of a fleet.
 * Demonstrates:
 * - Utility class (only static methods, no objects)
 * - Static methods that call each other
 * - Recursion instead of a loop
 */
public final class FleetCalculator {

    private FleetCalculator() {
        throw new UnsupportedOperationException("FleetCalculator has only static methods");
    }

    /**
     * Prices of at least 50000 get a discount of 10 %.
     */
    public static double discountedPrice(double price) {
        return price >= 50000.0 ? price * 0.9 : price;
    }

    /**
     * Sum of the discounted prices, calculated recursively.
     */
    public static double totalPrice(List<Double> prices) {
        if (prices.isEmpty()) {
            return 0.0;
        }
        return discountedPrice(prices.getFirst()) + totalPrice(prices.subList(1, prices.size()));
    }
}
