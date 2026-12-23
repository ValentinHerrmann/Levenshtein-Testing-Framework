# Levenshtein - Code Example 01

## Overview
This is the "student" side of the example exercise: the reference solution in
[`assignment/src`](assignment/src/io/github/valentinherrmann/example/vehicles) that the instructor tests in
[`test/`](test/io/github/valentinherrmann/example/tests) run against. Each class has a wrapper in
[`test/.../wrappers`](test/io/github/valentinherrmann/example/tests/wrappers) that describes it for the
Levenshtein Testing Framework; see the [Quick Start](https://valentinherrmann.github.io/Levenshtein-Testing-Framework/quick-start/) and [Writing Tests](https://valentinherrmann.github.io/Levenshtein-Testing-Framework/writing-tests/) for how the tests work.

The code demonstrates several key object-oriented programming concepts in Java: interface constants, interface implementation, abstract super classes, super-class inheritance, method overriding, method overloading and constructor overloading. It uses a simple vehicle hierarchy with a `Driveable` interface and an `AbstractVehicle` abstract class, along with a concrete `Car` class that implements and extends these structures. The utility class `FleetCalculator` adds static methods and recursion.

Each concept has its own clearly named element, so every kind of naming deviation can be demonstrated on it while the structure stays coherent.


## Concepts Demonstrated

### 1. ✅ Interface-Constants
**File**: `Driveable.java`
```java
public interface Driveable {
    double MAX_SPEED = 200.0;  // Interface constant (public static final)
    // ...
}
```

### 2. ✅ Interface-Implementation
**File**: `Car.java`
```java
public class Car extends AbstractVehicle implements Driveable {
    @Override
    public void start() { ... }

    @Override
    public double getSpeed() { ... }
}
```

### 3. ✅ Abstract Super Class
**File**: `AbstractVehicle.java`
```java
public abstract class AbstractVehicle {
    protected String manufacturer;
    protected int year;

    public abstract double calculateCost();  // Abstract method
}
```

### 4. ✅ Super-Class Inheritance
**File**: `Car.java`
```java
public class Car extends AbstractVehicle implements Driveable {
    public Car(String manufacturer, int year, double price) {
        super(manufacturer, year);  // Calls superclass constructor
        // ...
    }
}
```

### 5. ✅ Method Overriding
**File**: `Car.java`

**a) Overriding abstract method:**
```java
@Override
public double calculateCost() {
    return price * 0.1;  // Implements abstract method from AbstractVehicle
}
```

**b) Overriding concrete method:**
```java
@Override
public String getInfo() {
    return super.getInfo() + " - $" + price;  // Overrides concrete method
}
```

**c) Implementing interface methods:**
```java
@Override
public void start() { ... }

@Override
public double getSpeed() { ... }
```

### 6. ✅ Method Overloading
**File**: `Car.java`
```java
// Same method name, different parameters
public double calculateCost() {
    return price * 0.1;
}

public double calculateCost(int years) {
    return price * 0.1 * years;
}
```

### 7. ✅ Constructor Overloading
**File**: `Car.java`
```java
// Constructor 1 - with all parameters
public Car(String manufacturer, int year, double price) {
    super(manufacturer, year);
    this.price = price;
    this.speed = 0.0;
}

// Constructor 2 - with default price
public Car(String manufacturer, int year) {
    this(manufacturer, year, 20000.0);  // Calls other constructor
}
```

### 8. ✅ Utility Class
**File**: `FleetCalculator.java`
```java
public final class FleetCalculator {
    private FleetCalculator() {  // No objects: only static methods
        throw new UnsupportedOperationException("FleetCalculator has only static methods");
    }

    public static double discountedPrice(double price) { ... }
}
```

### 9. ✅ Recursion
**File**: `FleetCalculator.java`
```java
public static double totalPrice(List<Double> prices) {
    if (prices.isEmpty()) {
        return 0.0;
    }
    return discountedPrice(prices.getFirst()) + totalPrice(prices.subList(1, prices.size()));
}
```

## Structure Overview

```mermaid
classDiagram
    direction BT
    class Driveable {
        <<interface>>
        +double MAX_SPEED$
        +start() void
        +getSpeed() double
    }
    class AbstractVehicle {
        <<abstract>>
        #String manufacturer
        #int year
        +AbstractVehicle(String manufacturer, int year)
        +getManufacturer() String
        +getYear() int
        +calculateCost()* double
        +getInfo() String
    }
    class Car {
        -double price
        -double speed
        +Car(String manufacturer, int year, double price)
        +Car(String manufacturer, int year)
        +getPrice() double
        +calculateCost() double
        +calculateCost(int years) double
        +getInfo() String
        +start() void
        +getSpeed() double
    }
    class FleetCalculator {
        -FleetCalculator()
        +discountedPrice(double price)$ double
        +totalPrice(List~Double~ prices)$ double
    }
    Car --|> AbstractVehicle : extends
    Car ..|> Driveable : implements

    note for Driveable "Interface constant:\nMAX_SPEED = 200.0 is implicitly\npublic static final"
    note for AbstractVehicle "Abstract superclass:\ncalculateCost() must be\nimplemented by subclasses"
    note for Car "Constructor overloading: Car(String, int, double), Car(String, int)\nMethod overloading: calculateCost(), calculateCost(int)\nMethod overriding: calculateCost(), getInfo(), start(), getSpeed()"
```


## Usage

### Example 1: Constructor Overloading
```java
// With all parameters
Car car1 = new Car("BMW", 2023, 35000.0);

// With the default price
Car car2 = new Car("Toyota", 2022);  // price = 20000.0
```

### Example 2: Method Overloading
```java
Car car = new Car("BMW", 2023, 30000.0);

double annual = car.calculateCost();      // 3000.0 (10% of price)
double total = car.calculateCost(5);      // 15000.0 (5 years)
```

### Example 3: Method Overriding
```java
Car car = new Car("BMW", 2023, 30000.0);

// Calls overridden method
String info = car.getInfo();  // "BMW (2023) - $30000.0"
```

### Example 4: Interface Usage
```java
Car car = new Car("BMW", 2023, 30000.0);

car.start();                  // Sets speed to 10.0
double speed = car.getSpeed(); // Returns 10.0
double max = Driveable.MAX_SPEED; // Access interface constant: 200.0
```
