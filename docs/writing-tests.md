# Writing Tests

How to describe the expected classes with wrappers, generate the structural tests, and write behavioural tests
that still run when the student deviates slightly.

[Quick Start](quick-start.md) shows a complete first test; this page is the reference for everything after it.

## Wrapper cheat sheet

| Wrapper | Constructors | Describes |
|---|---|---|
| `ClassWrapper<T>` | `(name, package, modifiers...)`<br>`(name, package, superClassWrapper, interfaceWrappers, modifiers...)` | A class, abstract class, interface, enum or record. `superClassWrapper == null` means "extends `Object`". |
| `AttributeWrapper<T, V>` | `(this, name, type, modifiers...)` | A field, e.g. `(this, "price", double.class, "private")` |
| `MethodWrapper<T, R>` | `(this, name, returnType, modifiers...)`<br>`(this, name, returnType, new Class<?>[]{paramTypes}, modifiers...)`<br>`(this, name, returnType, new Object[]{paramTypes}, modifiers...)` | A method, e.g. `(this, "calculateCost", double.class, new Class<?>[]{int.class}, "public")` |
| `ConstructorWrapper<T>` | `(this, "public")` (no parameters)<br>`(this, new Class<?>[]{paramTypes}, modifiers...)`<br>`(this, new Object[]{paramTypes}, modifiers...)` | A constructor, e.g. `(this, "public")` for `public Car()` |

Where a type is expected (`type`, `returnType`, an entry of `paramTypes`), you can pass a `Class<?>`, the
`ClassWrapper` of a student class, or a `Supplier<ClassWrapper<?>>`. A parameter list that contains a wrapper is an
`Object[]`; see [Student classes as member types](#student-classes-as-member-types).

* **Modifiers** are plain strings: `"public"`, `"private"`, `"protected"`, `"static"`, `"final"`, `"abstract"`, ...
  A typo throws `IllegalArgumentException` as soon as the wrapper is created. Every modifier of the student's
  element that you do not list is reported as unexpected; mark harmless extras as optional with a `?` suffix
  (`"public", "final?"`). See [Modifiers](matching.md#modifiers).
* **Member wrappers must be (non-static) fields** of your `ClassWrapper` subclass. That's how the
  structural tests find them.
* **Every `ClassWrapper` subclass implements `getObj(boolean forceNew)`**, which defines the default
  instance, usually by delegating to `getObj(forceNew, constructorWrapper, args...)`.
* Nothing is looked up when a wrapper is created. Each wrapper looks up its element **once**, on first use,
  inside a supervised test.

## Inheritance and interfaces

Pass the wrappers of the expected superclass and interfaces to the subclass wrapper, and create them in
dependency order (see `beforeAll()` in
[`TestManager`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-maven/test/io/github/valentinherrmann/example/tests/TestManager.java)):

```java
// interface Driveable
driveable = new DrivableWrapper<>();
// abstract class AbstractVehicle
vehicle = new AbstrWrapper<>();
// class Car extends AbstractVehicle implements Driveable
car = new CarWrapper<>(vehicle, driveable);

// inside CarWrapper:
public CarWrapper(ClassWrapper<?> superClass,
                  ClassWrapper<?>... interfaces) {
    super("Car", "org.example.exam", superClass, interfaces, "public");
    ...
}
```

The superclass and interface checks compare the classes the wrappers *found*, so a deviating superclass
name still counts. Inheriting indirectly, or implementing an additional interface, is `DEVIATES`. An attribute that
the student declares again in the subclass is ignored, unless you
[report it](matching.md#an-attribute-declared-again-in-the-subclass).

## Student classes as member types

If an attribute, return or parameter type is itself a student class, pass its `ClassWrapper` instead of a
`Class<?>`. The type is looked up only when the member is checked, so:

* a **missing** student class only makes that type (or the parameters) `MISSING`. The member's name and
  modifiers are still checked, and nothing throws while the wrappers are built;
* a **misnamed** student class within the threshold is found like any other class, and the member uses it;
* two classes that **refer to each other** work, whichever wrapper is built or checked first.

Messages show the type by its expected simple name (`Drummer`), also if the class is missing.

Because member wrappers are built in the wrapper's constructor, refer to a class whose wrapper does not exist
yet in one of two ways:

```java
// 1. by name: a light wrapper without members, found like any other class
ClassWrapper<?> drummerType = ClassWrapper.reference("Drummer", "org.example.band");

// 2. via a supplier of the full wrapper, evaluated when the member is checked
Supplier<ClassWrapper<?>> drummerType = () -> TestManager.drummer;
```

Inside `GuitaristWrapper`'s constructor:

```java
drummer     = new AttributeWrapper<>(this, "drummer", drummerType, "private");
getDrummer  = new MethodWrapper<>(this, "getDrummer", drummerType, "public");
setDrummer  = new MethodWrapper<>(this, "setDrummer", void.class, new Object[]{drummerType}, "public");
constructor = new ConstructorWrapper<>(this, new Object[]{double.class, drummerType}, "public");
```

Parameter lists are `Object[]` here, each entry a `Class<?>`, a `ClassWrapper` or a supplier. A lambda written
directly into the array needs a cast, `(Supplier<ClassWrapper<?>>) () -> TestManager.drummer`, so prefer a
variable or `ClassWrapper.reference(...)`. A supplier that still returns `null` when the member is checked throws
`IllegalStateException` (wrong initialisation order in the test). `getExpectedType()`, `getExpectedReturnType()`
and `getParamTypes()` return `null` for a student class that is missing.

## Structural tests

```java
@TestFactory
List<DynamicTest> structure() {
    return StructuralLevenshtein.namedStructuralTestFactory(
            DetailLevel.ONE_PER_MEMBER_CATEGORY, driveable, vehicle, car);
}
```

| Detail level | Generated tests |
|---|---|
| `ONE_FOR_EVERYTHING` | `Structural[all]` |
| `ONE_PER_CLASS` | `Structural[Car]`, ... |
| `ONE_PER_MEMBER_CATEGORY` | `Class[Car]`, `Constructors[Car]`, `Attributes[Car]`, `Methods[Car]`, ... |
| `ONE_PER_MEMBER` | `Class[Car]`, `Constructor[public Car(String, int)]`, `Attribute[Car.price]`, `Method[Car.public void start()]`, ... |

Pick the level that matches your grading granularity: each generated test is its own test case (on
Artemis, too), and both build tools report it with the name above.

* **Names on Artemis:** Artemis stores points and visibility by test name. A name stays the same when you add other
  classes. It changes with the name of the class and, with `ONE_PER_MEMBER`, with the expected signature.
* **Unique names:** pass each class to only one call. Two calls for the same class, also in different test classes or
  hidden tests, both create e.g. `Class[Car]`, and Artemis scores a result with two tests of the same name with 0.
  Use `ONE_FOR_EVERYTHING` in only one call: its test is always named `Structural[all]`, whatever the classes are.
  Artemis ignores upper and lower case, so with `ONE_PER_MEMBER` the attributes `SIZE` and `size` of one class
  collide, too; use `ONE_PER_MEMBER_CATEGORY` for such a class.
* **Hidden structural tests** are registered like [hidden case groups](#partial-points-with-case-groups).
* `structuralTestFactory(level, wrappers...)` creates the same tests, but Maven reports them with the factory method
  and the position (`structure()[1]`, `structure()[2]`, ...), so another class can move the points to other tests. It
  is there for exercises that already use these names, see
  [Structural tests by name with Maven](migration.md#structural-tests-by-name-with-maven).
* A test that checks more than one element starts its failure message with the number of correct ones
  ("This test checks 7 elements together (5 of them correct) and passes only if all are correct."), so students
  see why one wrong element fails the whole test.
* The order is deterministic; duplicate names within one call get a `#2` suffix instead of replacing each other.
* A group without wrappers gets no test (e.g. no `Attributes[OpenAirStage]` for a subclass without own
  attributes), because it would always pass, also for an untouched template. `structuralTestFactory(level,
  false, wrappers...)` still generates them.
* Student code only runs inside the generated tests, i.e. supervised by Ares.
* If one element cannot be checked, that element is reported and the rest of the test continues. Only an
  element that was checked and matches exactly passes: one that cannot be checked is reported by every
  structural test that contains it.

## Behavioural tests

```java
Object car = carWrapper.newObj();                  // new default instance
carWrapper.start().invokeOnSpecificObject(car);    // student's method
double speed = carWrapper.speed().getValue(car);   // (private) attribute
carWrapper.speed().setValue(car, 0.0);
double cost = carWrapper.calculateCost().invoke(); // on the default instance
Object other = carWrapper.constructor().invoke(25000.0);

// getter and setter (see "Getters and setters" below)
carWrapper.testGettersSetters(carWrapper.price(), carWrapper.getPrice(), carWrapper.setPrice());

// expected exception (a MethodWrapper for "void setYear(int)")
IllegalArgumentException e = carWrapper.setYear()
        .invokeExpectingException(IllegalArgumentException.class, car, -1);
```

Every call goes to the element the wrapper *found*, so a test written for `price` runs against the student's
`prize`.

| Call | Target |
|---|---|
| `invoke(args...)`, `getValue()`, `setValue(value)` | the cached default instance (`getObj()`), or `null` for static members |
| `invokeOnSpecificObject(obj, args...)`, `getValue(obj)`, `setValue(obj, value)` | `obj` |
| `getObj()` | the cached default instance of the current test. The cache is only reused for the same constructor and arguments. |
| `newObj()` / `getObj(true)` / `getObj(true, constructorWrapper, args...)` | always a new instance |
| `setCachedObj(obj)` | pins an object you created yourself as the default instance, also for the tests that follow |

Every test starts with a new default instance: `@LevenshteinTest` forgets the cached one before each test, so an
object that one test changed cannot decide the result of the next. To keep it across tests, set
`LevenshteinSettings.setNewDefaultObjectPerTest(false)`.

Static members: pass `null` as the object, or use `invoke(...)` / `getValue()`.

With `LevenshteinSettings.setRedeclaredAttributesDeviate(true)`, `setValue` also writes an
[attribute declared again in a subclass](matching.md#an-attribute-declared-again-in-the-subclass), while `getValue`
reads the superclass attribute only.

To check what a subclass constructor passes to `super(...)`, even if the superclass constructor is wrong, add
[`assertPassesToSuper(...)`](independent-tests.md#a-subclass-constructor-calls-a-broken-superclass-constructor) to the
behaviour test.

### When the student's element is missing or throws

* A `MISSING` element fails the call with "... is not implemented as expected. See structural Tests for details".
  A `DEVIATES` element (typo, other numeric type, more general type, extra modifier, ...) is used as it is.
* An exception thrown by student code fails the test with a [failure block](#reporting-failures): the method,
  the argument values and the exception's type and message as `Actual:`. No stack trace and no cause are
  attached. Errors of the virtual machine (`StackOverflowError`, `OutOfMemoryError`, ...) are mistakes of the
  student code, too, and are reported the same way. A `StackOverflowError` adds a hint on endless recursion, an
  `OutOfMemoryError` a hint on a loop that never stops growing. The tests after it run normally.

  ```text
  Method:   createMedley(List)
  Scenario: standard cases
  Input:    ["Intro", "Chorus", "Bridge", "Outro"]
  Actual:   OutOfMemoryError: Java heap space
  Hint: an OutOfMemoryError usually means that a loop keeps making a String or a list bigger and never ends.
  ```

* Arrays and collections with more than ten elements are shortened in the `Input:` line
  (`[0, 1, 2, 3, 4, 5, 6, 7, 8, 9, … (+90)]`). They are shown as they were passed, even if the student's code
  changed them; so is the text of a `StringBuilder`.
* Ares security violations are passed through unchanged, also if the student's code wraps them in another exception
  (see [Blocked operations](#blocked-operations)) and when a student's `toString()` causes one while the message is
  built. A `toString()` that throws anything else is shown with the class of the object and the
  type of what it threw, e.g. an endlessly recursing one as `Playlist (toString() threw StackOverflowError)`.
  The `getMessage()` of a student's own exception class is treated the same way
  (`(getMessage() threw IllegalStateException)`), and a message of more than 1000 characters is cut.
* A failure inside the call that the student code did not throw itself (an argument or result that does not
  fit the student's type, an abstract method, an object of a class without `extends`, a mock) is shown as a
  failure block of the call: its message in the `Actual:` line, below the method, the text of
  `invokeWithContext` and the `Input:` line. A failure block raised inside the call keeps its lines and gets
  the `Scenario:` line of the call if it has none.
* An exception that a task of the student code threw in another thread is recognized inside its
  `ExecutionException` or `CompletionException`, see [Exceptions from other threads](#exceptions-from-other-threads).
* A failure of a constructor starts with `Constructor:` instead of `Method:`:

  ```text
  Constructor: FestivalStage(String[])
  Input:       ["front", "back"]
  Actual:      NullPointerException
  ```

### Expected exceptions

`invokeExpectingException(type, obj, args...)` (methods) and `invokeExpectingException(type, args...)`
(constructors) pass if the student's code throws `type` or a subclass, and return the exception for further
checks. If nothing or something else is thrown, the test fails with a failure block whose `Expected:` line names
the exception type.

A security violation reported by Ares, an `AssertionError` and an error of the virtual machine
(`StackOverflowError`, `OutOfMemoryError`, ...) only count if you expect exactly that kind. With a supertype
such as `RuntimeException.class` or `Throwable.class`, a security violation is still passed on and a stack
overflow still fails the test. An exception with Ares' exception as cause does not count as the expected one, see
[Blocked operations](#blocked-operations).

If the student throws an own class with the simple name of the expected one (e.g. an own
`IllegalArgumentException`), also in [another thread](#exceptions-from-other-threads), the `Expected:` and
`Actual:` lines show the full class names.

```java
IllegalArgumentException e = carWrapper.constructor()
        .invokeExpectingException(IllegalArgumentException.class, -1.0);
assertThat(e.getMessage()).contains("price");
```

### Blocked operations

If Ares blocks an operation of the student's code (e.g. a file or a thread that the policy does not permit), the test
shows the message of Ares, no matter how its exception arrives:

* It may be the cause of any other exception, also through several levels, e.g. after
  `catch (ExecutionException e) { throw new RuntimeException(e); }`. A test that expects the outer exception fails with
  the message of Ares, too.
* It may end a static initialiser, e.g. in `static final List<String> LINES = Files.readAllLines(path)` or a method that
  this line calls. The JVM reports the reason only for the first use of the class; the framework normally shows the
  message of Ares for later uses, too.

A `SecurityException` that the student's code creates itself is an ordinary cause: a method that throws
`new LoginException("denied", new SecurityException("wrong password"))` passes a test that expects `LoginException`.
Thrown directly, or in a task of another thread, it only counts if you expect `SecurityException.class`.

If a correct solution needs the operation, permit it in the policy, see
[Permissions for files and threads](ares-setup.md#5-permissions-for-files-and-threads).

### Exceptions from other threads

`Future.get()` and `CompletableFuture.join()` wrap the exception of a task in an `ExecutionException` or
`CompletionException`. If the student's method passes such a wrapper on, the framework looks at the exception
inside it (also through several wrappers):

* The `Actual:` line shows both, so students see that the exception comes from a task:

  ```text
  Method:   sumInParallel(List)
  Input:    [1, 2, 3]
  Actual:   ExecutionException: IllegalStateException: no result
  ```

  A wrapper with a message of its own (`new ExecutionException("no result", e)`) keeps that message instead,
  also inside another wrapper: `ExecutionException: CompletionException: song 7 failed`.
* A security violation, an `AssertionError` and an error of the virtual machine in a task are treated as if they
  had been thrown in the same thread: they only count if you expect exactly that kind, also not for
  `ExecutionException.class`. The first two are passed on without the wrapper, a `StackOverflowError` or
  `OutOfMemoryError` fails the test with its hint. A task that your test passes to the student's code to see its
  failure forwarded should therefore throw an ordinary exception.
* `invokeExpectingException(IllegalStateException.class, ...)` also passes if the student's method throws an
  `ExecutionException` or `CompletionException` caused by an `IllegalStateException`, and returns the
  `IllegalStateException`. If students must unwrap the exception themselves, expect the supertype
  `Exception.class`, which returns what the method threw, and check the type yourself:
  `assertThat(e).isInstanceOf(IllegalStateException.class)`.
* A test that expects `ExecutionException.class`, `CompletionException.class` or a supertype gets the wrapper
  itself, unless it contains one of the errors above. With several wrappers, it gets the outermost one that
  matches.

Only these two types (and their subclasses) are looked into: a `RuntimeException` with a cause is reported as it
is, unless the cause is a [blocked operation](#blocked-operations). An exception of a task whose result the student's
code never asks for does not reach the test.

### Many generated inputs

`invokeWithContext(() -> "case " + i + ", seed " + seed, args...)` and
`invokeOnSpecificObjectWithContext(context, obj, args...)` show the text in the `Scenario:` line of the failure.
The supplier is only evaluated if the call fails. To check many cases and report one of them, run them with
[`Failure.forEachCase`](#checking-many-cases).

### Arrays as arguments

`invoke`, `invokeOnSpecificObject`, `invokeExpectingException`, `getObj(forceNew, constructorWrapper, args...)`
and `ConstructorWrapper.invoke` take `Object... args`. Java spreads an object array (`String[]`, `Integer[]`,
...) passed there into several arguments; a primitive array (`boolean[]`) is passed as one. Pass a single array
argument as `(Object) array`:

```java
stage.constructor().invoke((Object) spotlights);
```

A wrong number of arguments is reported as `IllegalArgumentException` (an error in the test) with this hint.

If the student declared an array of the wrapper type (`Boolean[]` for `boolean[]`) or vice versa, the student's code
gets a converted copy. After the call, changed elements are copied back into your array, so you can check a method
that sorts its argument in place as usual. The two arrays are different objects; for tests about copies of arrays, see
[Arrays of the wrapper type](matching.md#arrays-of-the-wrapper-type). Only
[`testGettersSetters`](#arrays-changed-in-place) always passes copies and leaves your sample arrays as they are.

### Numbers

Numbers are converted to the student's numeric type: arguments (`invoke(2.5)` for a student's `float`
parameter), `setValue` and results. A value that does not fit (`2.5` or `300` for a `byte`, `1e300` for a
`float`) fails with a readable message instead of being changed; see [Matching](matching.md#types). For
`getValue` and `setValue` the message names the attribute, the value and both types.
`getValue(obj)` and `setValue(obj, value)` on an object of a class that does not extend the attribute's class
(e.g. the student left out `extends`) fail with "Class C does not extend P, so it has no attribute a.".
If the student's type is more general (`Object` for `double`), the value is passed in the expected type.
`Utils.safeCast(value, type)` converts numeric results in the same way (e.g. `int` → `double`), and arrays of a
primitive type and its wrapper (e.g. `Integer[]` → `int[]`). It fails with a readable message instead of producing
a `ClassCastException` later.

## Getters and setters

`testGettersSetters` tests the getter and/or setter of an attribute; you only pass the wrappers. Call it in
your own test method:

```java
@Test
void priceGettersSetters() {
    car.testGettersSetters(car.price(), car.getPrice(), car.setPrice());          // getter and setter
    car.testGettersSetters(car.price(), car.getPrice());                           // getter only (= testGetter)
    car.testGettersSetters(car.price(), car.setPrice());                           // setter only
    car.testGettersSetters(car.price(), (Double p) -> p >= 0, car.getPrice(), car.setPrice()); // setter condition
    car.testGettersSetters(car.price(), List.of(1.5, 99.0, 0.0), car.setPrice());  // own sample values
}
```

* A method wrapper without parameters is the getter, one with one parameter the setter (any order).
* A getter or setter with another common name, e.g. `isPrice()` or `price()` for `getPrice()`, is missing by
  default. It can be accepted as a deviation, see
  [Getters and setters with another name](matching.md#getters-and-setters-with-another-name).
* Up to three subtests run, each on a new instance: **setter -> attribute** (the setter stores the value),
  **attribute -> getter** (a value written into the attribute via reflection is returned; for a `final`
  attribute only the current value is compared) and **setter -> getter**. Subtests whose getter or setter
  was not given are skipped. The cached default instance (`getObj()`) is not changed.
* Sample values are generated for primitives, their wrappers, `String` and enums: five different values (so
  hard-coded getters and setters ignoring their argument fail), plus `null` for reference types if no
  primitive is involved. Other types (arrays, own classes, ...) need own sample values.
* A student type with another numeric type (e.g. `float` or `int` instead of `double`) is `DEVIATES`, and
  the generated values fit it (whole numbers for `int`), so the deviation only costs the structural point.
  Own sample values are used as they are: a value that does not fit (e.g. `2.5` for an `int`) fails its cases
  with a failure block of the setter or getter; the other values are still checked.
* The same holds for an array of the wrapper type (`Boolean[]` for `boolean[]`) and a more general type (`Object`
  for `double`): pass the sample values, and write the setter condition, for the expected type.
* **Consistently another type** (e.g. a `String` attribute with a `String` getter and setter where `double` is
  expected): the test runs with values of the student's type, so it checks that the getter and setter work, and
  only the [structural tests](matching.md#a-found-element-with-another-type) report the type. This applies to
  `testGettersSetters` and `testGetter` if all of these hold:
  * you pass no own sample values and no setter condition;
  * the attribute is found, and its type does not match the expected one;
  * each getter and setter you pass would be found if exactly the student's type were expected: the getter
    returns it, the setter takes it;
  * sample values can be generated for the student's type (primitives, their wrappers, `String`, enums) and,
    if you pass a setter, also for the expected type.

  `null` is only a sample if the expected type and the student's type are both reference types. A getter or
  setter whose name deviates does not count if another method wrapper of the class expects that name with as many
  parameters. If the default object cannot be created because its constructor takes the student's type as well and
  matches otherwise, the test uses an object [created without constructor](#independent-tests-and-mocks) (not for
  a `final` attribute, whose value the constructor sets). Field initializers do not run for such an object, so if a
  case fails on it, the test reports the constructor instead. This does not apply to the constructor of a nested
  class that lacks the expected `static`. Every other test that needs these elements still fails. Pass own sample
  values or a setter condition if the type matters.
* Values are compared by content (`Objects.deepEquals`, and the text of a `StringBuilder` or `StringBuffer`, also in
  an array), so a getter or setter may store or return a copy of an array or a `StringBuilder`; failure messages
  show the elements (`[true, false]`) or the text. Pass at least two
  different values: a single sample that equals the start value of the attribute does not detect a setter that
  does nothing. Objects of a class that does not override `equals` (e.g. a student class) are only equal to
  themselves, so for them the very same object is required.
  To require the very same object for all reference values, set
  `LevenshteinSettings.setGettersSettersRequireSameObject(true)` (see [Configuration](#configuration)). An array that
  has to be converted on its way (e.g. a `Boolean[]` attribute with a `boolean[]` getter) is never the same object.
  A change in place is noticed, see [Arrays changed in place](#arrays-changed-in-place).
* **Setter condition** (`Predicate`, e.g. `v -> v != null`): values that satisfy it must be stored; for other
  values the setter must keep the old value or throw an exception. A condition that throws itself (e.g. a
  `NullPointerException` for `null`) marks the value invalid. Only setters are checked; more complex rules
  need a behavioural test of your own.
* Every subtest runs with every sample value. If a case fails, the test fails with the
  [failure block](#reporting-failures) of the first failing case and the number of failed cases. A
  `StackOverflowError` or `OutOfMemoryError` of a later case is shown instead, so students see its hint. The
  `Scenario:` line names the subtest:

```text
Method:   getPrice()
Scenario: attribute -> getter, attribute price
Input:    price = 2.50
Expected: 2.50
Actual:   30000.00
(10 of 15 cases failed)
```

* A case that fails only because a different object was stored or returned (a copy, or a new object) can show
  the same text after `Expected:` and `Actual:`. Such a block ends with a hint, and a failed case whose content
  differs is shown in preference to it, so e.g. a getter hard-coded as `return new boolean[]{};` is reported
  with `Expected: [true, false]` / `Actual: []` rather than with the sample `[]`. If all failed cases differ
  only as objects (e.g. `return spotlights.clone();` with the same object required):

```text
Method:   getSpotlights()
Scenario: attribute -> getter, attribute spotlights
Input:    spotlights = []
Expected: []
Actual:   []
(3 of 3 cases failed)
Hint: Expected and Actual are different objects, but the very same object is required: the setter must store and the getter must return the object itself, not a copy or a new object.
```

* An exception of the getter or setter is shown as `Actual: IllegalStateException: message`. For an invalid
  value (setter condition) `Expected:` reads `value rejected (unchanged 2.50 or exception)`.
* A missing getter, setter or attribute, and one with another type (except in the case above), fails with the
  usual short "... is not implemented as expected".

* Wrong use (two getters, a method with two parameters, a condition without setter, no sample values for an
  unsupported type) throws an `IllegalArgumentException`.

### Arrays changed in place

`testGettersSetters` gives the student's code a copy of each array sample (also of nested arrays and of the texts in
it) and of each `StringBuilder` or `StringBuffer`, and compares with your sample. Your samples stay as they are, also
if the same object is required. So these mistakes fail:

* a setter that changes an element and stores the array;
* a getter that changes an element of the attribute, e.g. sorts it, also if it returns a copy with the right content;
* a setter that should reject an invalid value, but changes the old array and throws no exception.

```text
Method:   setTracks(int[])
Scenario: setter -> attribute, attribute tracks
Input:    setTracks([2, 1])
Expected: [2, 1]
Actual:   [3, 1]
(6 of 9 cases failed)
```

What counts is the content that is stored or returned: a setter that stores a copy may change the array it got.
If it must not, check that with a test of your own.

Collections and other objects, also as elements of an array, are not copied, so a change inside them is not noticed.
Pass unmodifiable collections as samples, e.g. `Collections.unmodifiableList(Arrays.asList(1, 2))`: for a valid value,
a getter or setter that changes the collection then fails with an `UnsupportedOperationException`. `List.of(...)`,
`Set.of(...)` and `Map.of(...)` are also unmodifiable, but a correct setter that checks `list.contains(null)` fails for
them with a `NullPointerException`. Failure messages show the first ten elements, so keep sample arrays short.

## Recursion, loops and streams

If an exercise requires recursion or streams, or forbids loops or streams, check it in a test of its own:

```java
@Test
void sumIsRecursiveWithoutLoops() {
    calculator.sum().assertRecursive();
    calculator.sum().assertNoLoops();
}
```

**These rules look only at how the code is written; always combine them with a behaviour test.**

| Call | Checks |
|---|---|
| `classWrapper.assertNoLoops()`, `assertNoStreams()` | the whole class with its nested classes, constructors, initialisers and lambdas |
| `methodWrapper.assertNoLoops()`, `assertNoStreams()` | the method and all student methods it calls |
| `methodWrapper.assertUsesStreams()` | the method or a student method it calls uses a stream |
| `methodWrapper.assertRecursive()` | the method or a student method it calls calls itself, directly or through other methods |

A failure names the method and the line:

```text
Method:   sum(int[])
Expected: no loop (for, while, do-while)
Actual:   loop in Calculator.sum(int[]), line 12
          loop in Calculator.add(int[], int), line 21
```

* **The student's code does not run**: the checks read the compiled classes, so an endless loop fails readably.
* **What a method check follows**: helpers, other student classes, overriding methods, constructors, lambdas and
  method references created in these methods, and the `toString()` of a student object whose text is needed
  (`"" + next`, `String.format("%s", next)`). Classes you provide in the student sources are followed, too, so a loop
  there fails `assertNoLoops()` of a method that calls it.
* **What a method check does not follow**: a lambda stored in a field, and an object that the method uses only through
  an interface of the JDK (e.g. `Runnable`). For a rule about the whole class, use the check on the class wrapper.
* **What counts as a stream**: every call or method reference of `java.util.stream` or with a stream as result, e.g.
  `list.stream()`, `text.chars()`, `Files.lines(...)` or `Collectors.toList()`. A variable of type `Stream` alone
  does not count.
* **Neither loop nor stream**: `forEach`, `replaceAll` and `removeIf` of a collection or map, `Arrays.setAll`.
* **What counts as recursion**: every recursion that the method reaches, also in a helper or between several
  methods, e.g. from `List.length()` to `Node.length()`. Calls through an interface of the JDK, e.g.
  `next.get()` of a `Supplier` that a student class implements, count here and for `assertUsesStreams()`. A call
  through an interface or superclass, e.g. `shape.area()`, counts as a call of every class that implements it, also
  of classes the exam provides.
* **Which recursion is not recognised**: recursion through a lambda stored in a field, through the text of a collection
  or array (`"" + children`), through the text of a value declared as `Object` (`Object rest = next;`), through the
  generated `toString()` of a record, or through `ForkJoinPool.invoke`. If a correct solution may use one of these,
  do not require recursion with `assertRecursive()`.
* **Only in the class check**: static initialisers, and methods that only the JDK calls (such as `compareTo` during
  sorting). Use the class check as well if a rule holds for a whole class.
* **Line numbers**: depending on the compiler, a line of the loop header or the first statement of the body. A loop
  whose body always ends in the first round is not reported.
* A missing class or method fails with the usual short "... is not implemented as expected". A method without code
  (e.g. an abstract one) fails as well: use the wrapper of the class that implements it.

## Reporting failures

Behavioural failures share one format: exceptions of student code, `invokeExpectingException`,
`testGettersSetters`, and your own checks through `Failure`. The labels follow
`LevenshteinSettings.setLanguage(...)`; lines that are not set are left out:

```text
Method:   calculateLoudness(double, double)
Scenario: generated case 3, seed 2040003
Input:    volume = 12.50, crowdNoise = 3.00
Expected: 31.25
Actual:   27.00
```

Use `Failure` for your own checks, so students see the same format there:

```java
double actual = wrapper.calculateLoudness().invoke(12.5, 3.0);
if (Math.abs(actual - 31.25) > 1e-9) {
    throw Failure.of(wrapper.calculateLoudness())          // Method line: name and parameter types
            .scenario("generated case 3, seed 2040003")
            .input("volume = 12.50, crowdNoise = 3.00")    // or .arguments(12.5, 3.0)
            .expected(31.25).actual(actual)
            .cases(2, 10)                                 // adds "(2 of 10 cases failed)"
            .error();
}
```

* `Failure.of(methodWrapper)`, `Failure.of(constructorWrapper)` or `Failure.of("any text")` start a block.
* `.expected(value)` / `.actual(value)` format values the same way everywhere (`Failure.format`): `double` and
  `float` with two decimals (`LevenshteinSettings.setDecimals(n)` changes that; the separator is always a
  dot), strings and every other `CharSequence` (e.g. a `StringBuilder`, also an empty one) in double quotes,
  characters in single quotes, `null`, arrays and lists in brackets.
  `.expectedText(...)` / `.actualText(...)` show a text as it is. A `String` and a `StringBuilder` look the same
  in the block, so compare their text in your check (`"ab".contentEquals(actual)`), not with `equals`.
* `.thrown(exception)` shows an exception as `Actual: IllegalStateException: message`. A `StackOverflowError`
  or `OutOfMemoryError` (also as the cause of another exception) adds its hint below the block.
* `.error()` returns the `AssertionError` to throw. It never has a cause, so students see no stack trace.
* `Failure.call(() -> ...)` runs student code and turns any exception or error, also an `OutOfMemoryError`,
  into a block (`Actual:` only); failures and Ares security violations are passed on unchanged. Prefer the
  wrappers' `invoke...` methods, whose block also shows the method and the input.
* `.cases(failed, total)` adds "(n of m cases failed)". `Failure.forEachCase` (below) counts the cases for you.

Structural failures ("Class X in package Y is not implemented as expected.") keep their short form.

### Checking many cases

`Failure.forEachCase(cases, body)` runs a check for every case and fails with one block plus the number of
failed cases:

```java
Failure.forEachCase(List.of(0, 1, 5, 20), n -> {
    String actual = wrapper.repeat().invoke("ab", n);
    if (!actual.equals("ab".repeat(n))) {
        throw Failure.of(wrapper.repeat()).arguments("ab", n)
                .expected("ab".repeat(n)).actual(actual)
                .error();
    }
});
```

```text
Method:   repeat(String, int)
Input:    "ab", 20
Actual:   OutOfMemoryError: Java heap space
(2 of 4 cases failed)
Hint: an OutOfMemoryError usually means that a loop keeps making a String or a list bigger and never ends.
```

* All cases run. Only failures (`AssertionError`) are counted; any other exception passes on at once, so call
  student code through the wrappers or `Failure.call`, which turn its exceptions into blocks.
* The block shown is the first `StackOverflowError` or `OutOfMemoryError` of the student code, so students see
  its hint even if an earlier case only returned a wrong value. Without one, it is the first failure.
* A failure that is not a `Failure` block (e.g. from AssertJ) gets the line "(n of m cases failed)" appended
  and keeps its type with the expected and actual values. A block that already counts cases of its own (e.g.
  from `testGettersSetters`) keeps its count.

### Partial points with case groups

Artemis weights whole tests, so one test over all cases gives no points if a single case fails.
`Failure.caseGroupTestFactory(name, body, groups...)` creates one test per named case group instead, and each group
gets its own weight in Artemis:

```java
@TestFactory
List<DynamicTest> chooseProp() {
    return Failure.caseGroupTestFactory("testChooseProp", key -> {
                String actual = wrapper.chooseProp().invoke(key);
                if (!Objects.equals(actual, expectedProp(key))) {
                    throw Failure.of(wrapper.chooseProp()).arguments(key)
                            .expected(expectedProp(key)).actual(actual)
                            .error();
                }
            },
            Failure.caseGroup("knownKeys", List.of("a", "b", "c", "d")),
            Failure.caseGroup("unknownKeys", List.of("x", "")));
}
```

This creates the tests `testChooseProp[knownKeys]` and `testChooseProp[unknownKeys]`, in this order and with these
names in both build tools. Each test runs [`Failure.forEachCase`](#checking-many-cases) on the cases of its group,
so a failure shows one block and "(n of m cases failed)" for the group.

* **Names:** Artemis knows a test only by its name. Choose the names once and keep them: a renamed group is a new
  test without a weight. Students see the names, in every exercise variant, so use neutral ones that do not give
  the solution away. Avoid commas and parentheses, which separate the tests of a task in the problem statement.
  A test name must be unique in the whole exercise, hidden tests included: if a result contains two tests with
  the same name, Artemis scores the whole result with 0.
* **Registration:** Artemis lists the tests after the first build of the solution; set their weights then. Before
  its `@Deadline`, a hidden factory fails as a whole and its groups are not reported. To register the groups of
  hidden tests, add Ares' `@ActivateHiddenBefore` with a time before the exam starts and build the solution
  before that time. Every solution build between that time and the `@Deadline` (e.g. after a change of the tests)
  deactivates the groups again, because they are missing in its result, and inactive tests give no points. So
  build the solution again after the deadline, check that the groups are active, and only then build the
  submissions.
* **Cases** of different types work with a body for their common type. For several arguments, use a record as case.
* **Independent groups:** every group starts with a new default object (`getObj()`) and with reset static
  attributes and without static mocks, as every test method does. JUnit runs `@BeforeEach` only once for all groups, so prepare objects in
  the body.
* **Supervision and timeout:** Ares supervises every group on its own, and the `@StrictTimeout` applies to each
  group, not to the whole factory. An endless loop still halts the JVM: with Maven, all results of the test class
  are lost, also those of groups that already passed; Gradle keeps the groups before it. Put a method that is
  likely to loop into its own test class (see
  [Ares 2 behaviour worth knowing](ares-setup.md#ares-2-behaviour-worth-knowing)).
* **Student code belongs into the body**, never into the factory method: an exception there loses all groups at
  once, and Artemis then reports none of them.
* **Wrong use** throws an `IllegalArgumentException`: a blank name, no groups, or two groups with the same name
  (ignoring case, as Artemis does) fail the factory; a group without cases fails its own test, because it would always pass.

### Detecting resource errors

`Failure.isResourceError(e)` tells whether a failure comes from a `StackOverflowError` or an `OutOfMemoryError`
of the student code (also as the cause of another exception), without reading the message. Use it for your own
loops over cases, e.g. to prefer such a block:

```java
AssertionError shown = null;
for (int n : inputs) {
    try {
        check(n);
    } catch (AssertionError e) {
        if (shown == null || (!Failure.isResourceError(shown) && Failure.isResourceError(e))) {
            shown = e;
        }
    }
}
if (shown != null) {
    throw shown; // Failure.forEachCase also adds "(n of m cases failed)"
}
```

It works for the blocks of the wrappers, `Failure.call`, `testGettersSetters` and your own `.error()`, which stay
plain `AssertionError`s without a cause. A block copied into a new error (`new AssertionError(e.getMessage())`)
is no longer recognized.

## Abstract classes and interfaces (Byte Buddy)

Abstract classes and interfaces are instantiated through a Byte Buddy subclass, using the actual
constructor (including `protected` ones). The subclass is defined in the package of the student's class, so
an abstract class that is not `public` and a constructor without a visibility (both only deviations) can be
instantiated, too. Concrete classes are **always** created with their own
constructor, so `final` classes and `getClass()`-based `equals` work. Calling an abstract method on such
an instance throws `AbstractMethodError`; test interface behaviour through an implementing class.

## Independent tests and mocks

A mistake in one student member should fail only the tests of that member. `newObjWithoutConstructor()`,
`newObjOverriding(...)` and `mock()` create objects without running a student constructor, replace single student
methods with test code and record calls. `mockStatic()` does the same for the static methods of a class. See
[Independent Tests and Mocks](independent-tests.md).

## Utility classes

A class with only static methods needs no object, and its constructor often throws an exception. Let `getObj` return
an object that is created without the constructor:

```java
public class FleetCalculatorWrapper<T> extends ClassWrapper<T> {
    private final ConstructorWrapper<T> constructor = new ConstructorWrapper<>(this, "private");
    private final MethodWrapper<T, Double> discountedPrice = new MethodWrapper<>(
            this, "discountedPrice", double.class, new Class<?>[]{double.class}, "public", "static");
    // totalPrice and the getters of the wrappers

    public FleetCalculatorWrapper() {
        super("FleetCalculator", "org.example.exam", "public", "final?");
    }

    @Override
    public Object getObj(boolean forceNew) {
        return newObjWithoutConstructor();
    }
}
```

The object is only used if a student forgot `static`: the structural test reports the missing modifier, and the
behavioural tests call the method on this object. `invoke(...)` calls a static method without an object.

```java
calculator.discountedPrice().invoke(80000.0);
calculator.constructor().invokeExpectingException(UnsupportedOperationException.class);
```

The example exercise tests such a class completely, in
[`TestUtility`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-maven/test/io/github/valentinherrmann/example/tests/TestUtility.java):
`totalPrice` has one test for the result, one for the use of `discountedPrice` (see
[static mocks](independent-tests.md#a-method-under-test-calls-a-static-method)) and one for the recursion (see
[Recursion, loops and streams](#recursion-loops-and-streams)), so most mistakes cost only one of them.

## Tests with files

The policy must permit the file operations, see [Permission for files](ares-setup.md#permission-for-files). Give the
student's method the path as a parameter, so every test can use a file of its own:

```java
@LevenshteinTest
@Policy(value = "test/FilesPolicy.yaml", withinPath = "classes/org/example/exam/files")
class ScoreFileTest {

    /** A new folder for every test below test/sandbox; JUnit deletes it afterwards. */
    static class SandboxFolder implements TempDirFactory {
        @Override
        public Path createTempDirectory(AnnotatedElementContext element, ExtensionContext test) throws IOException {
            return Files.createTempDirectory(Files.createDirectories(Path.of("test/sandbox")), "run");
        }
    }

    @TempDir(factory = SandboxFolder.class)
    Path folder;

    @Test
    void appendAddsALine() throws IOException {
        Path file = Files.write(folder.resolve("scores.txt"), List.of("Ada;3"));

        scores.append().invoke(file.toString(), "Bob;5");

        List<String> lines = Files.readAllLines(file);
        if (!lines.equals(List.of("Ada;3", "Bob;5"))) {
            throw Failure.of(scores.append())
                    .input("file with the line \"Ada;3\", new line \"Bob;5\"")
                    .expected(List.of("Ada;3", "Bob;5")).actual(lines)
                    .error();
        }
    }

    @Test
    void missingFileThrows() {
        scores.readAll().invokeExpectingException(IOException.class, null, folder.resolve("missing.txt").toString());
    }
}
```

* **The factory is needed:** a normal `@TempDir` lies in the temporary folder of the system, where the policy permits
  nothing.
* **Prepare and check files in the test**, not with other methods of the student. So a wrong `append` does not fail the
  tests of `readAll`.
* **Compare lines** (`Files.readAllLines`), not the whole text, unless the line separator or the last line break is part
  of the task.

## Tests with threads

The policy must permit thread operations, see [Permission for threads](ares-setup.md#permission-for-threads). This
test checks that `runAll(tasks, threads)` runs exactly four tasks at the same time and returns the results in order:

```java
@LevenshteinTest
@StrictTimeout(10)
@Policy(value = "test/ThreadsPolicy.yaml", withinPath = "classes/org/example/exam/tasks")
class RunAllTest {

    private static final int THREADS = 4;

    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger peak = new AtomicInteger();
    private final CountDownLatch together = new CountDownLatch(THREADS);

    /** Waits until four tasks run at the same time and records the peak. */
    private class Task implements Callable<Integer> {
        private final int number;

        Task(int number) {
            this.number = number;
        }

        @Override
        public Integer call() throws InterruptedException {
            peak.accumulateAndGet(running.incrementAndGet(), Math::max);
            try {
                together.countDown();
                together.await(2, TimeUnit.SECONDS);   // bounded: goes on if the tasks run one after the other
                Thread.sleep(50);                      // gives a fifth task the time to show up
                return number;
            } finally {
                running.decrementAndGet();
            }
        }

        @Override
        public String toString() {
            return "task " + number;
        }
    }

    @Test
    void runsFourTasksAtATime() {
        List<Task> tasks = IntStream.range(0, 2 * THREADS).mapToObj(Task::new).toList();

        Object results = runner.runAll().invoke(tasks, THREADS);

        Failure failure = Failure.of(runner.runAll()).arguments(tasks, THREADS);
        if (!List.of(0, 1, 2, 3, 4, 5, 6, 7).equals(results)) {
            throw failure.expected(List.of(0, 1, 2, 3, 4, 5, 6, 7)).actual(results).error();
        }
        if (peak.get() != THREADS) {
            throw failure.expectedText(THREADS + " tasks at the same time")
                    .actualText("at most " + peak.get()).error();
        }
    }
}
```

A solution that runs the tasks one after the other fails like this:

```text
Method:   runAll(List, int)
Input:    [task 0, task 1, task 2, task 3, task 4, task 5, task 6, task 7], 4
Expected: 4 tasks at the same time
Actual:   at most 1
```

* **A latch instead of a stopwatch:** the latch opens as soon as four tasks run, so a slow machine does not change the
  result. A measured running time depends on the load of the machine.
* **Every wait has a limit.** Without one, a solution without threads would wait for the other tasks until the
  timeout. Add up the longest waits (here at most 3 × 2 s) and set the `@StrictTimeout` above the sum.
* **The peak counter finds too many threads, too:** with an unlimited thread pool, the fifth task arrives during the
  short sleep.
* **Check results in the test method**, not in the tasks: a task should only throw an ordinary exception if the test is
  about passing it on, see [Exceptions from other threads](#exceptions-from-other-threads).
* **One test class per student method.** A solution that hangs often ends the JVM, not only with an endless loop: with
  Maven, all results of the test class are lost, see
  [Ares 2 behaviour worth knowing](ares-setup.md#ares-2-behaviour-worth-knowing).
* **`supplyAsync` without an executor** runs in the common pool, which runs two tasks at a time in the templates, see
  [Threads of the common pool](ares-setup.md#threads-of-the-common-pool). Let the task ask for an executor if more
  tasks must run at the same time.
* **Missing synchronization** shows up only sometimes. Use many threads and many repetitions in one test, so that it
  gives the same result in every run.

## Configuration

Configure at runtime in a static initializer of your test class (or in `@BeforeAll`):

```java
static {
    // feedback language, default: DEUTSCH
    LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
    // name deviation in percent of the longer name, default: 20 each
    LevenshteinSettings.setClassNameDeviationThreshold(10);
    LevenshteinSettings.setMethodNameDeviationThreshold(20);
    LevenshteinSettings.setAttributeNameDeviationThreshold(20);
    // decimals of double/float values in failure messages, default: 2
    LevenshteinSettings.setDecimals(2);
    // testGettersSetters: equal content (false, default) or the same object (true) for reference values
    LevenshteinSettings.setGettersSettersRequireSameObject(false);
    // getters and setters also under another common name, e.g. isPrice() for getPrice(), default: false
    LevenshteinSettings.setGettersSettersAcceptOtherNames(false);
    // an attribute declared again in a subclass is a deviation, default: false
    LevenshteinSettings.setRedeclaredAttributesDeviate(false);
    // modifiers the specification does not list: DEVIATE (default) or IGNORE
    LevenshteinSettings.setUnexpectedModifiers(LevenshteinSettings.UnexpectedModifiers.DEVIATE);
    // a new default instance for every test (true, default) or one kept across tests (false)
    LevenshteinSettings.setNewDefaultObjectPerTest(true);
    // explanation below "missing modifier: ...", default: none
    LevenshteinSettings.setModifierHint(LevenshteinSettings.ElementKind.ATTRIBUTE, "private",
            "Attributes are always private.");
}
```

| Setting | Default | Effect |
|---|---|---|
| `setLanguage` | `DEUTSCH` | Language of every message (`ENGLISH` or `DEUTSCH`) |
| `set...NameDeviationThreshold` | `20` | How much of a name may differ, see [Name matching](matching.md#name-matching) |
| `setDecimals` | `2` | Decimals of `double`/`float` values in failure blocks (the separator is always a dot) |
| `setGettersSettersRequireSameObject` | `false` | `testGettersSetters` compares by content, or requires the very same object |
| `setGettersSettersAcceptOtherNames` | `false` | A getter or setter that is not found by its name may be found under [another common name](matching.md#getters-and-setters-with-another-name), as a deviation |
| `setRedeclaredAttributesDeviate` | `false` | An attribute that a subclass [declares again](matching.md#an-attribute-declared-again-in-the-subclass) is a deviation of that class, and `setValue` writes both |
| `setNewDefaultObjectPerTest` | `true` | Every test starts with a new default instance (`getObj()`); `false` keeps it until `forceNew` is requested |
| `setUnexpectedModifiers` | `DEVIATE` | `IGNORE` reports only an unexpected `static` of attributes and methods, and a missing expected `static` makes the element `MISSING`; see [Modifiers](matching.md#modifiers) |
| `setModifierHint` | none | Explanation shown as `Hint: ...` below a missing modifier of a class, constructor, attribute or method. The text is shown as written (not translated) and not for unexpected modifiers; `null` or a blank text removes it. With `IGNORE` (below), an element without the expected `static` is reported as missing without a modifier line, so a hint for `static` does not appear |

!!! warning "Set them before the first test"
    Set the settings in a static initializer or `@BeforeAll`, not in a test method or `@BeforeEach`:
    `@LevenshteinTest` looks up the attribute wrappers before each test (to reset attributes that are
    unexpectedly `static`), so a later change does not reach them.

`LevenshteinSettings.reset()` restores the defaults.

## Test annotations and timeouts

| Annotation | Use for | Composed of |
|---|---|---|
| `@LevenshteinTest` | public tests (students see the result) | `@Public` `@StrictTimeout(5)` `@MirrorOutput` `@ExtendWith(StaticStateReset.class)` |
| `@HiddenLevenshteinTest` | hidden tests (results shown after the `@Deadline`) | `@Hidden` `@StrictTimeout(5)` `@MirrorOutput` `@ExtendWith(StaticStateReset.class)` |

Both need your own `@Policy(...)` on the class, and hidden tests also an Ares `@Deadline` (class or method).
Without an Ares test-type annotation a test runs unsupervised.
A `@StrictTimeout` on the class or a method overrides the 5 seconds. (`regardingTimeouts` in the policy is not
enforced by Ares 2.2.1.) A hidden test class looks like a public one:

```java
@HiddenLevenshteinTest
@Deadline("2026-12-01 23:59")
@Policy(value = "test/SecurityPolicy.yaml", withinPath = "classes/org/example/exam")
class CarHiddenTest {
    @Test
    @StrictTimeout(10)   // this test may take longer
    void manyRandomCars() { ... }
}
```

## Grading overview for students

Which tests grade a task, and how many points each of them gives, is only in the settings of Artemis. Publish it in
the problem statement, so students know before the exam that every test gives all of its points or none.
`GradingOverview.markdown(rows...)` writes the table. Call it from a `main` method in your test folder and run that
from your IDE; it is not part of a test:

```java
public static void main(String[] args) throws IOException {
    LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
    Files.writeString(Path.of("GradingOverview.md"), GradingOverview.markdown(
            GradingOverview.test("chooseProp", "testChooseProp[knownKeys]", 2),
            GradingOverview.test("chooseProp", "testChooseProp[unknownKeys]", 1),
            GradingOverview.hiddenTests("chooseProp", 2),
            GradingOverview.test("Class Car", "Attributes[Car]", 1.5)));
}
```

```markdown
| Task | Test | Points |
|---|---|---:|
| chooseProp | `testChooseProp[knownKeys]` | 2 |
| chooseProp | `testChooseProp[unknownKeys]` | 1 |
| chooseProp | hidden tests | 2 |
| Class Car | `Attributes[Car]` | 1.5 |
| **Total** | | **6.5** |

Every test gives all of its points or none. A structural test checks a whole group of elements: if one of them is missing or deviates, the whole group gives no points.
```

* The table shows exactly the rows you pass; nothing is read from the tests or from Artemis. Copy names and points
  from Artemis, and create the table again when they change.
* **Do not list hidden tests by name.** `hiddenTests(task, points)` shows their points without a name. Leave the
  row out if students should not know that there are hidden tests; the total is then too small.
* A test that is listed twice, a blank name and negative points throw an `IllegalArgumentException`.
* The class with the `main` method belongs into `theFollowingClassesAreTestClasses`, like every class of the test
  folder.

## Exercise Variants

Keep all expected names and types in one place and read them in the wrappers, as in
[`example-maven/.../Constants.java`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-maven/test/io/github/valentinherrmann/example/tests/Constants.java):

```java
public static String concreteClass() {
    return switch (variant) {
        case DEFAULT -> "Car";
    };
}
```

## Organising larger test suites

The example splits the tests into three layers: `TestManager` carries the annotations and the
`@Test`/`@TestFactory` methods, `TestAbstr`/`TestImpl`/`TestInterface`/`TestUtility` hold the test logic as static
methods, and `wrappers/*` describe the classes. Only the annotated class needs `@LevenshteinTest` and
`@Policy`, but **every** helper class must be listed in `theFollowingClassesAreTestClasses`.
