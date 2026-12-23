# Independent Tests and Mocks

How to create objects without the student's constructor, replace single student methods, also static ones, with test
code, and check that a method was called or what a constructor passes to `super(...)`, so that a mistake in one student
member fails only the tests of that member.

## Why tests cascade

Two situations make failures cascade. In the first, the method under test calls another student method: if that method is wrong, the
test fails too. In the second, the test needs an object of a student class only as a value, but
`newObj()` runs the student's constructor. Four tools remove these dependencies. The first three run **no
constructor** of the student class, so a missing or broken constructor cannot fail the test.

| Call | Result |
|---|---|
| `newObjWithoutConstructor()` | an object of the class whose attributes keep their default values (`0`, `false`, `null`; field initialisers do not run either). Concrete classes, also `final` ones, keep their exact class. Abstract classes and interfaces get a generated subclass. |
| `newObjOverriding(Map.of(method, args -> result, ...))` | an object of a generated subclass in which each given method returns the result of its function |
| `mock()` | a `Mock`: overrides like `newObjOverriding`, plus a record of every call |
| `mockStatic()` | a `StaticMock`: replaces and records the static methods of a class, no object involved |

## A method under test calls another student method

Example (SE01E03): `isShowReady()` calls `getNumberOfSpotlights()`. Replace the called method, so that only `isShowReady` is tested:

```java
Object stage = stageWrapper.newObjOverriding(Map.of(stageWrapper.getNumberOfSpotlights(), args -> 3));
assertThat(stageWrapper.isShowReady().invokeOnSpecificObject(stage)).isTrue();
```

The student's `isShowReady()` runs unchanged. Its call `this.getNumberOfSpotlights()` (or
`getNumberOfSpotlights()`) goes to the test's function.

## The method under test must call a method of another object

Example (SE01E04): `Drummer.calculateLoudness(volume, crowdNoise)` must use
`guitarist.calculateLoudness(volume)`. Give the Guitarist a return value the student
cannot produce by inlining `volume * 10`, and check the call:

```java
Mock<?> guitarist = guitaristWrapper.mock()
        .override(guitaristWrapper.calculateLoudness(), args -> (int) args[0] * 7);
Object drummer = drummerWrapper.newObjWithoutConstructor();
drummerWrapper.guitarist().setValue(drummer, guitarist.obj());

assertThat(drummerWrapper.calculateLoudness().invokeOnSpecificObject(drummer, 5, 3)).isEqualTo(38);
guitarist.assertCalled(guitaristWrapper.calculateLoudness(), 1,
        () -> "Drummer.calculateLoudness(5, 3) must use calculateLoudness of its guitarist.");
```

## A method under test calls a static method

Example: `TextTools.normaliseAll(texts)` calls the static method `normalise(text)` of the same class. Replace
`normalise`, so that only `normaliseAll` is tested:

```java
StaticMock<?> tools = toolsWrapper.mockStatic()
        .override(toolsWrapper.normalise(), args -> "<" + args[0] + ">");

assertThat(toolsWrapper.normaliseAll().invoke(List.of("a", "b"))).isEqualTo(List.of("<a>", "<b>"));
tools.assertCalled(toolsWrapper.normalise(), 2);
```

Without an override the student's `normalise` runs, and the test only checks that it is called:

```java
StaticMock<?> tools = toolsWrapper.mockStatic();

toolsWrapper.normaliseAll().invoke(List.of("a", "b"));
tools.assertCalled(toolsWrapper.normalise(), 2,
        () -> "normaliseAll must use normalise for every text.");
```

The example exercise uses both variants in
[`TestUtility`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-maven/test/io/github/valentinherrmann/example/tests/TestUtility.java).
For the wrapper of such a class see [Utility classes](writing-tests.md#utility-classes).

## An object is needed only as a value

The Drummer's accessor tests need *some* Guitarist, but not a correct constructor of it:

```java
Object guitarist = guitaristWrapper.newObjWithoutConstructor();  // no Guitarist constructor runs
Object drummer = drummerWrapper.newObj();
drummerWrapper.setGuitarist().invokeOnSpecificObject(drummer, guitarist);
```

## Members that are expected to be `static`

Do not create a new object for each call:

```java
// wrong: works for a correct solution, but not if the student left out static
rate.setValue(office.newObjWithoutConstructor(), 0.5);
tax.invokeOnSpecificObject(office.newObjWithoutConstructor(), 10.0);

// right: without an object
rate.setValue(0.5);
tax.invoke(10.0);
```

A student who left out `static` has an instance attribute, so the value belongs to one object. The first version sets
it on one object and calls the method on another, so the test fails although only the structural test should report
the missing `static`. Without an object, `setValue`, `getValue` and `invoke` use the same default object for the whole
test, and the class itself for a `static` member. If no constructor may run, create **one** object with
`newObjWithoutConstructor()` and pass it to every call.

## A subclass constructor calls a broken superclass constructor

A test that creates a `Car` and reads the inherited `manufacturer` also fails if only the constructor of
`AbstractVehicle` is wrong. Check what the subclass itself is responsible for:

```java
carWrapper.constructor().assertPassesToSuper(0, 1);   // super(manufacturer, year)
```

The numbers are the positions of the parameters in the types of the constructor wrapper, starting at 0. A failure shows
the call:

```text
Constructor: Car(String, int, double)
Expected:    super(...) gets unchanged: manufacturer, year
Actual:      super(manufacturer, 2020), line 23
```

**These checks look only at how the code is written; always combine them with a behaviour test.** No student code
runs, so neither the superclass constructor nor a static initialiser can fail them. Use them only if the exercise asks
for the call of `super(...)`: a constructor that calls a setter instead fails.

| Call | Accepts |
|---|---|
| `assertPassesToSuper(positions...)` | the value of the parameter itself |
| `assertPassesDerivedToSuper(positions...)` | also a value computed from the parameter, e.g. `super(values.clone())`, `super(name.trim())` or `super(Math.max(0, price))` |

* **What counts as unchanged**: the parameter also through a local variable or `this(...)`, after a cast to a more
  general type, boxing or unboxing, an implicit conversion such as `int` to `double`, or `Objects.requireNonNull(name)`.
  Statements before `super(...)` that only check or read the parameter are allowed.
* **Which check to use**: use `assertPassesDerivedToSuper` if the exercise allows a copy or a correction of the value, or
  if a sample solution fails the strict check, e.g. one that calls an own helper method (`super(check(name))`).
* **Order**: parameters that are passed to the same type of the superclass constructor must be in the given order. If
  the order in the superclass is up to the students, check each parameter in a call of its own.
* **Further arguments**, e.g. constants, are not checked. For `super(side, side)` name the position twice:
  `assertPassesToSuper(0, 0)`.
* **Computed values**: `assertPassesDerivedToSuper` is generous. It does not check how a value is computed, in which
  order computed arguments are passed, or, if several parameters are used before `super(...)`, which of them a computed
  argument comes from. The behaviour test decides.
* A missing class or constructor fails with the usual "... is not implemented as expected". A constructor with deviating
  types, e.g. `Integer` for `int`, is checked like the expected one.

## `Mock` in detail

| Call | Effect |
|---|---|
| `override(method, args -> result)` | `method` runs the function. |
| `returning(method, value)` | `method` always returns `value`. |
| `othersReturnDefaults()` | Methods without an override return `0`, `false` or `null` instead of running the student's code (a full mock). `equals`, `hashCode` and `toString` without an override behave like those of `Object` (identity), so the object still works in lists, sets and messages. |
| `obj()` | Returns the object. It is created on the first call and stays the same; overrides added later apply to it as well. |
| `callCount(method)` | Returns the number of calls. |
| `calls(method)` | Returns the arguments of the recorded calls, in call order: the first 1000 calls per method (`Mock.MAX_RECORDED_CALLS`). Arrays are copied when the call is recorded; other objects are the ones passed. The recorded calls of one method keep at most 10 million array elements; `calls` fails for a method with a call beyond that, while the calls are still counted. |
| `assertCalled(method, times[, context])`, `assertNotCalled(method)` | Fails with the expected and actual number of calls and the recorded arguments, e.g. `Calls: (5), (7)`. |
| `resetCalls()` | Forgets all recorded calls, e.g. after preparing the object. |

* Methods are matched by the method the wrapper **actually found**, so a misspelt but tolerated name
  (`calculateLoudnes`) is still overridden. A `MethodWrapper` of a superclass or interface wrapper overrides
  the inherited method. Of an overloaded method, only the matching overload is overridden. Package-private
  methods can be overridden, too: the subclass is defined in the student's own package and class loader.
* The function gets the arguments in the parameter types the wrapper **expects**, e.g. an `Integer` for
  `int`, even if the student declared `long`. Its result is converted to the student's return type (numeric
  types are converted, e.g. `args -> 7` for a `double` method). If the student's return type is more general
  (`Object` for `double`), it is converted to the expected type, so the student's code gets `7.0`. Arrays of a
  primitive type and its wrapper are converted in both directions; changes the function makes to such an array are
  copied back into the student's array. If the function throws, or returns `null` for a primitive return type, the call fails like a call that
  throws.
* Methods without an override run the student's code, supervised by Ares. An abstract method
  without an override fails with "Method ... in class ... is abstract (it has no implementation)."
* The functions are test code, so Ares does not restrict them. They are called from student code, though,
  so keep them to plain computations.
* A missing class or method fails with the usual `MISSING` message. A class or method that cannot be
  overridden fails with a readable message, e.g. `Class Guitarist must not be declared final.` A method of a
  class that the mocked class does not extend or implement (e.g. the student left out `implements`) fails with
  `Class Guitarist does not extend or implement Musician, so it has no method ...`; calling such a method on an
  object (`invokeOnSpecificObject`) fails the same way.
  `calls`, `callCount`, `assertCalled` and `assertNotCalled` check the method in the same way, because calls
  of a `final`, `static` or `private` method cannot be counted.
* Only `mock()` records calls. The objects of `newObjOverriding` and `newObjWithoutConstructor` do not, since
  nobody can ask for them. A clone of a mock object (`super.clone()`) shares the mock: its calls are
  recorded there, and methods without an override run on the clone.

## `StaticMock` in detail

`mockStatic()` of a class wrapper starts a `StaticMock`. It offers the calls of `Mock` except `obj()`
(`override`, `returning`, `othersReturnDefaults`, `callCount`, `calls`, `assertCalled`, `assertNotCalled`,
`resetCalls`) with the same treatment of arguments, results and exceptions, and `close()`.

* **Who is seen:** every call of a static method of the class, whoever makes it: other student classes, the class
  itself (every step of a recursion counts), method references, lambdas, other threads and the test. `private`
  methods, `final` classes, interfaces, enums and records work, too. All static methods are recorded, also those
  without an override and the method under test, except the `values()` and `valueOf(String)` of an enum. A thread
  that student code started in an earlier test and that still runs is seen, too.
* **Calling the original:** while a function of the test runs, calls from its thread run the student's code and are
  not recorded, so a function may call the method it replaces.
* **`othersReturnDefaults()`** applies to static methods only, also to the method under test if it is in the class.
* **A forgotten `static`:** if the student declared an expected static method as an instance method, it is replaced
  and recorded for all objects of the class, so only the structural test fails.
  `UnexpectedModifiers.IGNORE` makes such a method `MISSING`.
* **Inherited methods:** a static mock covers the methods that the class itself declares. For an inherited static
  method, call `mockStatic()` on the wrapper of the superclass.
* **Initialisation:** a value that a static initialiser computes is always the student's own, e.g. in
  `static final String TITLE = Text.normalise(" a ")`. A call that a static initialiser makes, also through other
  methods, runs the student's code and is not counted by `calls`, `callCount` or `assertCalled`. The exception is a
  class that is first used after 1000 calls of the same method, or whose initialiser computes in another thread or in a
  recursion of about 500 levels: it can keep a replaced value for the rest of the test JVM. The mocked class is initialised before the mock starts; if it
  cannot be initialised, the test fails with a readable message.
* **End:** `close()` gives the class its own methods back; the recorded calls can still be checked. A class has one
  static mock at a time, so another `mockStatic()` ends the first one. `@LevenshteinTest` ends all static mocks
  after each test, after which only `close()` and `resetCalls()` can be used. So start a static mock in the
  test or in `@BeforeEach`, not in `@BeforeAll`. In
  [`caseGroupTestFactory`](writing-tests.md#partial-points-with-case-groups), start it in the body. In an own
  `@TestFactory`, it stays until closed or until the last dynamic test has run. A class without `@LevenshteinTest` has
  no reset: use try-with-resources.

The test JVM needs the Byte Buddy agent for this, see [Agent for static mocks](ares-setup.md#agent-for-static-mocks).

## Limits

With `mock()`, these cannot be replaced, and the call fails readably instead:

* `final` classes and methods, records, enums, sealed classes;
* `static` and `private` methods (a static or private static method can be replaced with `mockStatic()`);
* constructors; to test a subclass independently of the superclass constructor, see
  [above](#a-subclass-constructor-calls-a-broken-superclass-constructor).

Two more limits concern code that bypasses the methods:

* An attribute that student code reads directly is not affected by any override. Set it with
  `attribute.setValue(obj, value)`.
* A generated subclass is a different class, so a student's `getClass()`-based `equals` returns `false`
  against a real object.

`mockStatic()` has limits of its own:

* Constructors, static initialisers and classes of the JDK cannot be replaced.
* While a static mock runs, recursion in the class is limited to a few thousand levels, so do not combine it with a
  test of deep recursion.
* The first static mock of a test JVM takes about a quarter of a second, more without the preloaded agent. This
  counts towards the `@StrictTimeout`.

There are no argument matchers and no call-order checks. A function and `calls(method)` cover these.
