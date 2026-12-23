package io.github.valentinherrmann.example.tests;

import static io.github.valentinherrmann.example.tests.TestManager.*;

import io.github.valentinherrmann.levenshtein.Failure;
import io.github.valentinherrmann.levenshtein.StaticMock;

import java.util.ArrayList;
import java.util.List;

/**
 * Behavioral tests for the utility class FleetCalculator: static methods, no object involved.
 *
 * <p>{@code totalPrice} has three tests, so that most mistakes cost only one of them: the result, the use of
 * {@code discountedPrice} and the recursion.</p>
 *
 * @see io.github.valentinherrmann.example.tests.wrappers.FleetCalculatorWrapper
 */
public class TestUtility {

    /**
     * A utility class must not be instantiated: its constructor throws.
     */
    public static void testConstructorThrows() {
        fleetCalculator().constructor().invokeExpectingException(UnsupportedOperationException.class);
    }

    /**
     * Tests discountedPrice(double) below, at and above the limit.
     */
    public static void testDiscountedPrice() {
        Failure.forEachCase(List.of(0.0, 49999.0, 50000.0, 80000.0), price -> {
            double expected = price >= 50000.0 ? price * 0.9 : price;
            check(expected, fleetCalculator().discountedPrice().invoke(price),
                    Failure.of(fleetCalculator().discountedPrice()).arguments(price));
        });
    }

    /**
     * Tests the result of totalPrice(List). The static mock replaces discountedPrice, and all prices are below the
     * limit, so a wrong discountedPrice does not fail this test.
     */
    public static void testTotalPrice() {
        fleetCalculator().mockStatic().override(fleetCalculator().discountedPrice(), args -> args[0]);

        Failure.forEachCase(List.of(List.<Double>of(), List.of(100.0), List.of(100.0, 20.0, 3.0)), prices ->
                check(prices.stream().mapToDouble(Double::doubleValue).sum(),
                        fleetCalculator().totalPrice().invoke(new ArrayList<>(prices)),
                        Failure.of(fleetCalculator().totalPrice()).arguments(prices)));
    }

    /**
     * Tests that totalPrice(List) uses discountedPrice for every price. The student's discountedPrice runs, only its
     * calls are counted.
     */
    public static void testTotalPriceUsesDiscountedPrice() {
        StaticMock<?> calculator = fleetCalculator().mockStatic();

        fleetCalculator().totalPrice().invoke(new ArrayList<>(List.of(100.0, 20.0, 3.0)));

        calculator.assertCalled(fleetCalculator().discountedPrice(), 3,
                () -> "totalPrice([100.0, 20.0, 3.0]) must use discountedPrice for every price.");
    }

    /**
     * Tests that totalPrice(List) is recursive and has no loop. The check only looks at how the code is written, so
     * the result has a test of its own.
     */
    public static void testTotalPriceIsRecursive() {
        fleetCalculator().totalPrice().assertNoLoops();
        fleetCalculator().totalPrice().assertRecursive();
    }

    private static void check(double expected, double actual, Failure failure) {
        if (Math.abs(actual - expected) > 0.001) {
            throw failure.expected(expected).actual(actual).error();
        }
    }
}
