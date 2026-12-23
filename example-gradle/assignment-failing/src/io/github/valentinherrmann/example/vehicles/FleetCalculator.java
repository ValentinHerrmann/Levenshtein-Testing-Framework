package io.github.valentinherrmann.example.vehicles;

import java.util.List;

/**
 * FAILING EXAMPLE of the FleetCalculator class: every deliberate defect is marked with "FAILING EXAMPLE".
 */
public final class FleetCalculator {

    private FleetCalculator() {
        throw new UnsupportedOperationException("FleetCalculator has only static methods");
    }

    public static double discountedPrice(double price) {
        return price >= 50000.0 ? price * 0.9 : price;
    }

    /*  FAILING EXAMPLE: a loop instead of recursion -> assertNoLoops names the line  */
    /*  FAILING EXAMPLE: calculates the discount itself -> the static mock counts no call of discountedPrice  */
    public static double totalPrice(List<Double> prices) {
        double total = 0.0;
        for (double price : prices) {
            total += price >= 50000.0 ? price * 0.9 : price;
        }
        return total;
    }
}
