# Versions and Migrating

What changed between releases and how to update existing tests.

If you start a new exam, you do not need this page: the other guides describe the current release.

| Version | Highlights |
|---|---|
| **2026.11.1** | One failure format for behaviour failures (`Failure`), unexpected modifiers reported, a new default object for every test, student classes as member types, objects without constructor and mocks, docs site |
| 2026.11.0 | `testGettersSetters` (getter/setter tests with setter conditions and own sample values), failing example solution |
| 2000.0.0 | First release on Ares 2 and Java 25 |
| 1000.0.0 | Last release on Ares 1 (`0260.9.0` was published by accident instead of `0.9.0`; `1000.0.0` acts as `1.0.0`) |

## Unreleased

Changes since 2026.12.0. Existing tests need no change, except tests about copies of arrays (see the first entry).
Most entries only change student-facing texts; the first nine can change results, and so can the new settings for
getters and setters with another name and for attributes declared again, which are off by default.

* **More types deviate instead of being missing** (#53, #56): one rule holds for attributes, return types and
  parameters, see [Types](matching.md#types). The structural tests of these elements still fail, but behavioural
  tests now run on the student's element (before: "... is not implemented as expected"):
  * a method or constructor with a more general parameter type (`Object` or `Player` for `Forward`, `Object` for
    `double`);
  * an attribute or return type that is more general than an expected primitive type (`Object`, `Number` or
    `Comparable` for `double`);
  * an array of the wrapper type for an array of the primitive type and vice versa (`Boolean[]` for `boolean[]`,
    also nested), as attribute, return type or parameter. The arrays are converted, see
    [Arrays of the wrapper type](matching.md#arrays-of-the-wrapper-type).

  In all three cases the report of the element no longer says that the type does not match, and a method or
  constructor that was reported as `MISSING` is a `DEVIATION`. A method or constructor that was found before is
  still the one that is used: the new parameter types only count if there is no closer candidate. A test that
  relied on such an element being `MISSING` now runs.
  `Utils.safeCast` and `Utils.verifyType` follow the same rule. An argument or attribute value for a more general
  type of the student has the expected type: `setValue(obj, 3)` for an expected `double` stores `3.0` in a
  `Comparable` or `Object` attribute.

  A converted array is a different object than the array of the test. A test that is about copies of arrays needs an
  assertion of the actual type first, see [Arrays of the wrapper type](matching.md#arrays-of-the-wrapper-type).
* **Getters and setters with a consistently wrong type** (#54): `testGettersSetters` and `testGetter` calls
  without own sample values and without setter condition now run with the student's type if attribute, getter and
  setter consistently have the same other type, for which values can be generated (e.g. `String` for `double`),
  see [Getters and setters](writing-tests.md#getters-and-setters). Results that can change:
  * such a test passes if the getter and setter work (before: it failed);
  * if they do not work, it still fails, now with the failure block of the failing case (before: "... is not
    implemented as expected");
  * this also holds if the constructor of the default object takes that type as well: the test then uses an object
    created without constructor, and reports the constructor if a case fails.

  The structural tests of these elements and all other behaviour tests that need them still fail. To require the
  expected type in such a test too, pass own sample values or a setter condition.
* **Inner classes with a parameter of a missing class** (#53): a constructor of an inner class (`static` left out)
  is `MISSING` if one of its expected parameter types is a student class that does not exist, as for every other
  class (before: `DEVIATES`).
* **Exceptions from other threads** (#61): the framework looks into an `ExecutionException` or
  `CompletionException` that student code throws. See
  [Exceptions from other threads](writing-tests.md#exceptions-from-other-threads).
  * A security violation of Ares or an `AssertionError` inside it is passed on instead of being reported as an
    ordinary exception, and `invokeExpectingException` no longer accepts the wrapper then, also not for
    `ExecutionException.class`, `Exception.class` or `Throwable.class` (before: the test passed). The same holds
    for a `StackOverflowError`, an `OutOfMemoryError` or another error of the virtual machine, which fails the
    test. A setter that causes a security violation this way no longer counts as rejecting the value.
  * `invokeExpectingException(IllegalStateException.class, ...)` accepts an `ExecutionException` caused by an
    `IllegalStateException` and returns the cause (before: the test failed). With several wrappers, each of them
    may be the expected exception.
  * `Actual:` reads `ExecutionException: IllegalStateException: boom` (before:
    `ExecutionException: java.lang.IllegalStateException: boom`). An own exception class with the simple name of
    the expected one is shown with its full name inside the wrapper, too.
* **Message of Ares for wrapped exceptions** (#75): if Ares blocks an operation, the test shows the message of Ares also
  if its exception is the cause of any other exception, or if the operation runs in a static initialiser. See
  [Blocked operations](writing-tests.md#blocked-operations).
  * `invokeExpectingException` passes the exception of Ares on instead of accepting the outer one, e.g. a
    `RuntimeException` around it (before: the test passed). If this fails a correct solution, the policy lacks a
    permission that the solution needs. A `SecurityException` that the student's code creates itself is not affected.
  * If the static initialiser of a class fails for another reason, a call of its constructor or static method reports
    "Class C cannot be used because the initialisation of its static attributes fails. Error: ..." with the exception
    (before: Ares' "Could not invoke the method ..." without it, and "NoClassDefFoundError: Could not initialize class
    C" for later calls).
* **`StringBuilder` like a string** (#62): every `CharSequence` is shown in double quotes, so an empty
  `StringBuilder` is `""` (before: an empty line), and the `Input:` line shows the text of a `StringBuilder` as it
  was passed. `testGettersSetters` compares a `StringBuilder` or `StringBuffer` by its text: a getter or setter
  that copies it passes (before: only the very same object did), and one that changes the text fails (before: it
  passed), because the student's code gets a copy of each sample. To require the same object, set
  `LevenshteinSettings.setGettersSettersRequireSameObject(true)`; an invalid text that the setter writes into the
  old object then counts as a change, too (before: the test passed).
* **Arrays that a getter or setter changes in place** (#76): `testGettersSetters` gives the student's code a copy of
  each array sample and compares with the sample. A getter or setter that changes an element of the array and stores or
  returns it now fails, and so does a setter that rejects a value but changes the old array (before: the test
  passed). This also holds for a `StringBuilder[]`, for arrays of the wrapper type, and if the same object is
  required (then also for the text of a `StringBuilder`). A setter that stores a copy and changes the array it got
  passes (before: later cases with the same sample failed). Existing tests need no change, and their sample arrays
  stay as they are. See [Arrays changed in place](writing-tests.md#arrays-changed-in-place).
* **Own `@TestFactory` methods are reset like tests** (#59): `@LevenshteinTest` now also gives every class wrapper a
  new default object and resets unexpectedly `static` attributes before a `@TestFactory` method without
  `@BeforeEach` (before: the factory saw what the previous test left). Nothing is reset between its dynamic tests.
* **Recorded arguments of mocks are limited** (#59): a mock keeps at most 10 million array elements per method;
  `calls` fails for a method with a call beyond that (before: all arrays were copied).
* **Static mocks** (#59): `ClassWrapper.mockStatic()` replaces and records the static methods of a class, see
  [`StaticMock` in detail](independent-tests.md#staticmock-in-detail). To use it in an existing exam, add the agent
  lines of [Agent for static mocks](ares-setup.md#agent-for-static-mocks) to the build file; exams without
  `mockStatic()` need no change.
* **Recursion, loops and streams** (#60): new checks `assertNoLoops()` and `assertNoStreams()` of class and method
  wrappers, `assertUsesStreams()` and `assertRecursive()` of method wrappers, see
  [Recursion, loops and streams](writing-tests.md#recursion-loops-and-streams). They can replace own checks of the
  source or bytecode.
* **Arguments of `super(...)`** (#56): new checks `assertPassesToSuper(...)` and `assertPassesDerivedToSuper(...)` of
  constructor wrappers. They tell a wrong subclass constructor from a wrong superclass constructor, see
  [A subclass constructor calls a broken superclass constructor](independent-tests.md#a-subclass-constructor-calls-a-broken-superclass-constructor).
  Existing tests need no change.
* **Readable texts for mocks and foreign methods**: "cannot be overridden (final)" is now "must not be declared
  final", an abstract method without override reads "Method m in class C is abstract (it has no
  implementation)", and a method of a class that the object or mock does not extend or implement reads "Class
  C does not extend or implement S, so it has no method ..." (before: Ares' "parameters do not match the
  required signature" when calling it).
* **Private constructor of an abstract class runs**: `invoke` and `invokeExpectingException` on a constructor
  that a subclass cannot call (e.g. a student declared a utility class `abstract`) run the student's
  constructor instead of failing with `NoSuchMethodException`. "no exception was thrown" no longer names the
  generated subclass.
* **Another type is a deviation in the report**: an attribute, method or constructor that is found by its
  name (or, for a constructor, its number of parameters) but has another type is reported as `DEVIATION`
  with the student's signature and "type does not match: tests that need the expected type fail", instead of
  `MISSING` without it. Its verdict stays `MISSING`, so scores do not change (except for `testGettersSetters`,
  see above). See
  [How Matching Works](matching.md#a-found-element-with-another-type).
* **Failures inside a call**: a failure that the student code did not throw itself (an argument or result
  that does not fit, an abstract method, a class without `extends`, a mock) is now a failure block with the
  call's `Method:`, `Scenario:` and `Input:` lines and its message as `Actual:` (before: the message with an
  `Arguments: (...)` line below). A failure block from inside the call gets the call's `Scenario:` line.
* **Constructor label**: failures of a constructor start with `Constructor:` (German `Konstruktor:`) instead of
  `Method:`; the other labels of the block are aligned to it.
* **Same simple name**: if the student throws an own exception class with the simple name of the expected
  one, `Expected:` and `Actual:` show the full class names.
* **Missing superclass or interface**: a found class with a missing superclass or interface is reported as
  `DEVIATION` with the lines "missing superclass: X" / "missing interface: X" (before: `MISSING` without
  them). The verdict stays `MISSING`.
* **Attribute values**: `getValue` and `setValue` name the attribute, value and types if a value does not fit,
  and fail with "Class C does not extend P, so it has no attribute a." on an object of an unrelated class
  (before: the conversion message without the attribute, or a general access failure).
* **Own sample values that do not fit**: in `testGettersSetters`, a sample that does not fit the student's setter
  parameter or attribute (e.g. `0.1` for an `int`) fails its cases with a failure block of the setter or getter
  (before: a bare conversion message that stopped the whole test).
* **Generated classes**: an exception message that names a subclass generated for a mock or override (e.g. in a
  `ClassCastException`) shows the student's class instead (`Forward`, not `Forward$ByteBuddy$WrnzYUgR`).
* **Exception messages**: the module and class loader part of a JVM message (`(A and B are in unnamed module
  of loader 'app')`) is left out; a failure of the framework raised inside student code is shown without the
  `AssertionError:` prefix.
* **New: getters and setters with another name** (#56): with
  `LevenshteinSettings.setGettersSettersAcceptOtherNames(true)`, an expected getter or setter that is not found by
  its name may be found under another common name with exactly the expected types (e.g. `isPrice()` or `price()`
  for `getPrice()`), as a deviation, see
  [Getters and setters with another name](matching.md#getters-and-setters-with-another-name). The setting is off by
  default; without it, nothing changes.
* **New: attributes declared again in a subclass** (#56): with
  `LevenshteinSettings.setRedeclaredAttributesDeviate(true)`, an attribute that a student's subclass declares again,
  although the test expects it in the superclass only, is a deviation of the subclass, and `setValue` writes both
  attributes, see
  [An attribute declared again in the subclass](matching.md#an-attribute-declared-again-in-the-subclass). The setting
  is off by default; without it, nothing changes.
* **New: partial points** (#57): `Failure.caseGroupTestFactory` creates one test per case group. To split an
  existing test that uses `Failure.forEachCase`, turn it into a `@TestFactory` and name the groups; the new tests
  need weights in Artemis, and the old test disappears. See
  [Partial points with case groups](writing-tests.md#partial-points-with-case-groups).
* **New: grading overview** (#57): `GradingOverview.markdown` writes a table of tasks, tests and points for the
  problem statement. See [Grading overview for students](writing-tests.md#grading-overview-for-students).
* **New: structural tests by name with Maven** (#77): `StructuralLevenshtein.namedStructuralTestFactory` reports
  `Methods[Car]` instead of `structure()[4]`. Existing exercises need no change, `structuralTestFactory` keeps all
  reported names. The templates use the new method. See
  [Structural tests by name with Maven](#structural-tests-by-name-with-maven).
* **Clearer structural reports** (#55). Verdicts and scores do not change; tests that assert on message texts
  need updating.
  * The second line of a `DEVIATION` or `MISSING` report says what it means for the other tests, instead of "If
    possible actual will be used for further testing." The report of another type only says that the structural
    test fails.
  * A structural test that checks more than one element starts with "This test checks n elements together (m
    of them correct) and passes only if all are correct.".
  * A missing attribute or method is reported with the closest name in the student's class, see
    [The closest name of a missing element](matching.md#the-closest-name-of-a-missing-element).
  * The report of a class has lines for missing and unexpected modifiers, too (`interface` is left to the
    `Expect:` and `Actual:` lines).
  * `LevenshteinSettings.setModifierHint` adds your explanation below "missing modifier: ...", see
    [Configuration](writing-tests.md#configuration).
  * A method with another name and another number of parameters, or one that belongs to another wrapper, is
    reported as `MISSING`, no longer as a `DEVIATION` with another type (e.g. a setter for a missing getter).

* **Common pool with two threads in the templates** (#63): both templates start the tests with
  `-Djava.util.concurrent.ForkJoinPool.common.parallelism=2`. Existing exams need no change. Add the option if the
  students' code uses `supplyAsync` or `runAsync` without an executor, see
  [Threads of the common pool](ares-setup.md#threads-of-the-common-pool).
* **Guides for files and threads** (#63): policy entries in
  [Permissions for files and threads](ares-setup.md#5-permissions-for-files-and-threads), test recipes in
  [Tests with files](writing-tests.md#tests-with-files) and
  [Tests with threads](writing-tests.md#tests-with-threads). Existing exams need no change.
* **Utility class in the example exercise** (#63): `FleetCalculator` shows how to test static methods with a static
  mock and a rule for recursion, see [Utility classes](writing-tests.md#utility-classes).

### Structural tests by name with Maven

With Gradle, `namedStructuralTestFactory` and `structuralTestFactory(level, wrappers...)` report the same names, so
you can switch at any time. With Maven, switching renames every structural test, and Artemis treats a renamed test as
a new one: the old tests become inactive, and the new ones start with weight 1 and the default visibility of the
exercise. Leave an exercise that students already work on as it is. To switch before the start:

1. Note weight, bonus and visibility of the tests `structure()[1]`, `structure()[2]`, ... The new tests have the same
   order.
2. Replace `structuralTestFactory(level, wrappers...)` with `namedStructuralTestFactory(level, wrappers...)`. If
   several factories check the same class, merge them into one call, because
   [each name must be unique in the exercise](writing-tests.md#structural-tests). Several factories with
   `ONE_FOR_EVERYTHING` all report `Structural[all]`: use `ONE_PER_CLASS` instead.
   `structuralTestFactory(level, false, wrappers...)` has no counterpart: the tests of empty groups are gone.
3. Build the solution on Artemis and set weight, bonus and visibility of the new tests at once: until then, tests that
   were hidden before may be visible.
4. Refer to the new tests in the tasks of the problem statement and in the
   [grading overview](writing-tests.md#grading-overview-for-students).
5. Build the template and all existing submissions again, because their results belong to the old tests.

## Upgrading to 2026.11.1

The changes since 2000.0.0, for test suites written against 2000.0.0 or 2026.11.0. Coming from 1000.x, first
apply [the 2000.0.0 changes](#migrating-from-1000x-to-2000).

### What can turn existing tests red

* **Unexpected modifiers deviate** (#35). A modifier of the student's element that is neither expected,
  optional nor implicit (e.g. `private static boolean[] spotlights` where `private` is expected, an extra
  `abstract`, `final` or `synchronized`) fails the structural test with "unexpected modifier: ...". Mark
  harmless extras as optional with a `?` suffix, e.g. `"public", "final?"` for a utility class. See
  [Modifiers](matching.md#modifiers).
  * A wrapper of a `static` nested class must now expect `static`.
  * To keep the old behaviour, set `LevenshteinSettings.setUnexpectedModifiers(UnexpectedModifiers.IGNORE)`.
* **A missing expected `static` is a deviation instead of `MISSING`**: behavioural tests go on and call the
  method or read the attribute on the default object.
* **Every test starts with a new default object.** `@LevenshteinTest` and `@HiddenLevenshteinTest` forget the
  cached default instance (`getObj()`, also used by `invoke(...)`, `getValue()` and `setValue(...)` without an
  object) before each test, so an object that one test changed cannot decide the result of the next. A test that
  relied on the state an earlier test or `@BeforeAll` left in the default object now starts from a fresh one:
  prepare the object in the test or in `@BeforeEach`, or pin it with `setCachedObj(obj)`, which is kept. A
  wrapper subclass that writes the `obj` field directly must call `setCachedObj(obj)` instead. To keep the old
  behaviour, set `LevenshteinSettings.setNewDefaultObjectPerTest(false)`.
* **`invokeExpectingException` no longer accepts a security violation, an `AssertionError` or an error of the
  virtual machine for a supertype.** With `RuntimeException.class`, `Exception.class`, `Error.class` or
  `Throwable.class` as expected type, a `SecurityException` of Ares and an `AssertionError` are passed on and a
  `StackOverflowError` or `OutOfMemoryError` fails the test with the usual block. Before, the call returned
  them and the test passed. Expect the exact type (e.g. `StackOverflowError.class`) if that outcome is wanted.
* **An element that cannot be checked never passes its structural test.** If the lookup of a wrapper fails
  (e.g. a type supplier that returns `null`), every structural test that contains it reports "... could not be
  checked", and every use runs the lookup again. Before, only the first test reported it; later structural
  tests passed and behavioural tests failed with a `NullPointerException`.
* **Messages of behaviour failures changed** (#34). Exceptions of student code (`invoke`, `newObj`,
  `ConstructorWrapper.invoke`), `invokeExpectingException` and `testGettersSetters` report with one block of
  `Method:` / `Scenario:` / `Input:` / `Expected:` / `Actual:` lines (German: `Methode:`, `Szenario:`,
  `Eingabe:`, `Erwartet:`, `Tatsächlich:`). Tests that assert on message texts need updating:
  * "Calling method ... threw an exception: ...", "... should throw X, but: ..." and "Getter/setter test for
    attribute ...: ✅/❌ ..." are gone. An exception thrown by a student constructor is reported in the block,
    too.
  * `Arguments: (...)` became the `Input:` line; the text of `invokeWithContext` is the `Scenario:` line.
  * `testGettersSetters` shows only the first failing case plus "(n of m cases failed)" instead of one line
    per subtest. A missing getter or setter fails with the short structural message.
  * `double`/`float` values are shown with two decimals (`2.50`, `LevenshteinSettings.setDecimals`).
  * The `AssertionError` no longer has the student's exception as cause (no stack trace, no `Caused by`).
    Read the exception from `invokeExpectingException` if a test needs it.
  * A `StackOverflowError`, an `OutOfMemoryError` or any other `VirtualMachineError` of student code is a
    normal failure (with a hint on endless recursion or on a loop that never stops growing) instead of being
    rethrown (#44). Tests that expected the bare error, e.g. from `Failure.call`, now get an `AssertionError`
    with the failure block; `invokeExpectingException(OutOfMemoryError.class, ...)` still returns it.
  * A student's `toString()` that throws an error of the virtual machine while a message is built is shown as
    `(toString() threw OutOfMemoryError)` instead of failing the test with that error. The `getMessage()` of a
    student's exception class is treated the same way, and a message of more than 1000 characters is cut.
  * "The value ... cannot be converted to the expected type ..." shows the value like every other message
    (a string in quotes, a long `toString()` cut).
  * The old message constants are kept but `@Deprecated`.
* **No structural tests for empty groups.** `structuralTestFactory` no longer generates tests such as
  `Attributes[X]` for a class without attribute wrappers or `Constructors[X]` for an interface. They always
  passed, also for an untouched template. If your Artemis exercise gives points for one of them, remove it
  there, or keep the old tests with `structuralTestFactory(level, false, wrappers...)`.
* **Numbers are no longer changed silently.** `Utils.safeCast`, `setValue` and arguments for a deviating numeric
  parameter type fail with a readable message if the value does not fit the student's type (e.g. `2.5` → `int`,
  `200` → `byte`). Before, `safeCast` and `setValue` truncated or wrapped such values. Arguments are now
  converted to a deviating numeric parameter type (`2.5` → `float`); before, the call failed.
* **A wrong number of arguments** for `invoke(...)`, `ConstructorWrapper.invoke(...)` or `getObj(forceNew,
  constructorWrapper, args...)` is an `IllegalArgumentException` (an error in the test) instead of a failed
  test. Pass a single array argument as `(Object) array`.
* **Getters and setters compare arrays by content** (`Objects.deepEquals`). To require the same object, set
  `LevenshteinSettings.setGettersSettersRequireSameObject(true)`.

### API changes

* A literal `null` as return type (`new MethodWrapper<>(this, "m", null, ...)`) is ambiguous now; write
  `(Class<Object>) null`.
* A `null` entry in a parameter type array throws `IllegalArgumentException` when the wrapper is built.
* With `@LevenshteinTest`, attribute wrappers are looked up before each test. Configure `LevenshteinSettings`
  in a static initializer or `@BeforeAll`; changes inside a test method come too late for them.

### New features

* **`Failure`** for your own checks, so students see the same format there. See
  [Reporting failures](writing-tests.md#reporting-failures).
* **`Failure.isResourceError(e)`** and **`Failure.forEachCase(cases, body)`** (#46): tell a block of a
  `StackOverflowError` or `OutOfMemoryError` from a wrong result without parsing the message, and run many cases
  reporting one block plus "(n of m cases failed)", preferring such an error. Replace loops that look for
  `"OutOfMemoryError"` in the message by these. See [Checking many cases](writing-tests.md#checking-many-cases).
  `testGettersSetters` shows a `StackOverflowError` or `OutOfMemoryError` of a later case instead of the first
  failing case, too.
* **Clearer getter/setter failures for different objects** (#49): if a case of `testGettersSetters` fails only
  because a different object was stored or returned (same-object setting, or a class without `equals`), the block
  ends with a hint that the very same object is required, and a failed case whose content differs is shown in
  preference to it. Before, e.g. a hard-coded `return new boolean[]{};` could be reported as `Expected: []` /
  `Actual: []`.
* **Optional modifiers** with a `?` suffix, and `getMissingModifiers()` / `getUnexpectedModifiers()` on every
  wrapper.
* **`StaticStateReset`**: `@LevenshteinTest` and `@HiddenLevenshteinTest` reset attributes that are unexpectedly
  `static` before each test, so results do not depend on the order of the tests.
* **Inner instead of nested class**: an inner class where a `static` nested class is expected can still be
  instantiated (the outer instance is created automatically).
* **Abstract classes without a visibility**: an abstract class that is not `public`, or whose constructor has
  no visibility, is instantiated like any other abstract class. Before, the behavioural tests failed with an
  `IllegalAccessError`.
* A static attribute of a class whose static initializer fails is reported with "Could not access value of
  attribute ..." (or "Could not set value ...") and the cause, instead of a bare `ExceptionInInitializerError`.
* **Student classes as member types** (#33). `AttributeWrapper`, `MethodWrapper` and `ConstructorWrapper` accept
  a `ClassWrapper` (e.g. `ClassWrapper.reference("Drummer", pkg)`) or a supplier of one as type; parameter lists
  can be an `Object[]` that mixes them with `Class<?>`. Replace helpers like a copied `TypeWrapper.resolve(name)`
  with Byte Buddy placeholder classes by these. See
  [Student classes as member types](writing-tests.md#student-classes-as-member-types).
* **Independent tests** (#30): `ClassWrapper.newObjWithoutConstructor()`, `newObjOverriding(...)` and `mock()`.
  See [Independent Tests and Mocks](independent-tests.md).
* An `AssertionError` from inside a call (from Ares, a mock or a conversion) gets the arguments and the text of
  `invokeWithContext` as well.
* **Docs site** with search and the Javadoc: <https://valentinherrmann.github.io/Levenshtein-Testing-Framework/>.

## Migrating from 1000.x to 2000

**`2000.0.0`** is the first release of the Ares 2 / Java 25 line and contains these breaking changes:

| 1000.x | 2000.0.0 |
|---|---|
| Ares 1 (`de.tum.in.ase:artemis-java-test-sandbox`) | Ares 2 (`de.tum.cit.ase:ares`, provided), Java 25 |
| `@LevenshteinTest` = Ares 1 security annotations; **the sandbox was never active** because no `@Public`/`@Hidden` was included | `@LevenshteinTest` = `@Public @StrictTimeout(5) @MirrorOutput` (2026.11.1 adds `StaticStateReset`); plus `@Policy` + `SecurityPolicy.yaml` in the exam |
| `io.github.valentinherrmann.test.TestSettings` constants (inlined at compile time, not changeable) | `io.github.valentinherrmann.levenshtein.LevenshteinSettings` setters |
| `io.github.valentinherrmann.test.Messages.X` (String) | `io.github.valentinherrmann.levenshtein.Messages.X.get()` / `.format(...)` |
| `TestSettings.BASE_PACKAGE`, `variant` | in your own `Constants` |
| `getObj(boolean forceNew, boolean useByteBuddy)`, `useByteBuddy=false` for private members | `getObj(boolean forceNew)`; wrappers delegate to `getObj(forceNew, constructorWrapper, args...)`. Abstract classes and interfaces always use Byte Buddy, concrete classes never |
| `getObj(boolean useByteBuddy)` (returned the **cached** instance) | `getObj()` (cached) or `newObj()` / `getObj(true)` (new) |
| `getDynamicSubclassObj(Class<?>[] paramTypes, args...)` | `getDynamicSubclassObj(constructorWrapper, args...)` |
| `Utils.saveCast(...)` | `Utils.safeCast(...)` |
| `getMethodsWrappers()` | `getMethodWrappers()` |
| `setObj` writes `obj` directly | `setCachedObj(obj)` |
| Exceptions from student code: generic failure | type and message in the failure, `invokeExpectingException(...)` |

**Gradle or Maven?** Both work. The coordinates are unchanged
(`io.github.valentinherrmann:levenshtein-testing-framework`), but a 1000.x exam repository also needs the
Ares 2 build wiring (weaving, agent, reserved-package guard). Start from the
[Gradle](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-gradle/build.gradle)
or [Maven](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-maven/pom.xml)
template and see [Ares 2 Setup in Detail](ares-setup.md).
