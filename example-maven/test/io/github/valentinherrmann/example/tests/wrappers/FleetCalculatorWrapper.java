package io.github.valentinherrmann.example.tests.wrappers;

import static io.github.valentinherrmann.example.tests.Constants.*;

import io.github.valentinherrmann.levenshtein.*;

import java.util.List;

/**
 * Wrapper for the utility class FleetCalculator: only static methods and a constructor that throws.
 */
public class FleetCalculatorWrapper<T> extends ClassWrapper<T> {

    private final ConstructorWrapper<T> constructor;
    private final MethodWrapper<T, Double> discountedPrice;
    private final MethodWrapper<T, Double> totalPrice;

    public ConstructorWrapper<T> constructor() {
        return constructor;
    }

    public MethodWrapper<T, Double> discountedPrice() {
        return discountedPrice;
    }

    public MethodWrapper<T, Double> totalPrice() {
        return totalPrice;
    }

    public FleetCalculatorWrapper() {
        super(utilityClass(),
              BASE_PACKAGE,
              "public", "final?"); // "?": a missing final is no deviation

        constructor = new ConstructorWrapper<>(this, "private");

        discountedPrice = new MethodWrapper<>(
                this,
                discountMethod(),   // "discountedPrice"
                double.class,
                new Class<?>[]{double.class},
                "public", "static"
        );

        totalPrice = new MethodWrapper<>(
                this,
                totalMethod(),      // "totalPrice"
                double.class,
                new Class<?>[]{List.class},
                "public", "static"
        );
    }

    /**
     * The constructor throws, so the default object is created without it. It is only used if a student forgot
     * {@code static}: the behavioural tests of the method still run then.
     */
    @Override
    public Object getObj(boolean forceNew) {
        return newObjWithoutConstructor();
    }
}
