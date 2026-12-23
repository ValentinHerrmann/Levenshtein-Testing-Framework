# FAQ & Troubleshooting

Answers to common questions and fixes for typical problems, grouped by topic.

Each question is a heading, so you can link to it directly.

## Setup and build

### Does it work with Gradle?

Yes, and Gradle is the primary path of the [Quick Start](quick-start.md). The template is
[`example-gradle/`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/tree/main/example-gradle)
and CI runs it next to the Maven build. The framework itself is built and published with Maven, but it is an
ordinary Maven Central artifact that Gradle consumes like any other. See [Ares 2 Setup in Detail](ares-setup.md)
for the Gradle specifics.

### Which framework version do I get?

The templates take the newest release from Maven Central, release candidates included (`levenshteinVersion` =
`latest.release` in `build.gradle`, `levenshtein.version` = `[2000.0.0,)` in `pom.xml`). Set a fixed version there
to keep an exam on one release. These docs describe the newest release; changes between versions are listed in
[Versions and Migrating](migration.md).

### mockStatic() needs the Byte Buddy agent

Load `byte-buddy-agent.jar` with a second `-javaagent` option when the test JVM starts, as the templates do. See
[Agent for static mocks](ares-setup.md#agent-for-static-mocks).

### Gradle: "Gradle was selected but no Gradle descriptor is present"

The policy says `JAVA_USING_GRADLE_...`, but the test JVM's working directory has no `build.gradle`. Use the
project directory (Gradle's default) as working directory.

### Gradle: the test JVM exits with code 124 right at the start

Nested classes are run as stand-alone tests (Gradle, unlike Surefire, does not skip them). Add
`exclude '**/*$*'` to the `test` task.

## Ares and the sandbox

### The policy seems to have no effect

Check that the class carries `@LevenshteinTest` (or another Ares test-type annotation), that `withinPath` is
`classes/<student/package/path>`, that Ares is `provided` (Maven) or on `compileOnly` and `aspect` (Gradle), and
that `SecurityControlTest` of the example passes in your setup.

### All tests fail with "... was blocked by Ares"

The static analysis found a forbidden call somewhere in the student code (see the message). This is intended. If
the exercise legitimately needs the operation, grant exactly that in the policy, see
[Permissions for files and threads](ares-setup.md#5-permissions-for-files-and-threads).

### The test reports a `SecurityException`, but the student's code throws another exception

Ares blocked an operation, and the student's code used Ares' exception as the cause of its own one. The test shows the
message of Ares, because it names the actual reason, see
[Blocked operations](writing-tests.md#blocked-operations).

### The test JVM crashed with exit code 124

A test timed out in student code. Ares halts the JVM in that case, see
[Ares 2 behaviour worth knowing](ares-setup.md#ares-2-behaviour-worth-knowing).

### "Illegally overwrite" although the policy permits it

`FileWriter`, `PrintWriter` and `Files.newBufferedWriter(path)` also need `createAllFiles: true`, for an existing file,
too. See the table in [Permission for files](ares-setup.md#permission-for-files).

### A file in a `@TempDir` is blocked

The temporary folder of the system is not in the policy. Create the folder below `test/sandbox`, see
[Tests with files](writing-tests.md#tests-with-files).

### Threads are blocked although the policy permits them

Either the test starts more tasks than the policy permits, or the code uses `parallelStream()`, `parallel()` or
`Thread.startVirtualThread`, which are always rejected. See
[Permission for threads](ares-setup.md#permission-for-threads).

### A test with threads passes on my computer but fails on Artemis

The build server probably has fewer CPUs. Check that the test JVM starts with the option from
[Threads of the common pool](ares-setup.md#threads-of-the-common-pool), and do not measure running times, see
[Tests with threads](writing-tests.md#tests-with-threads).

## Matching and structural tests

### A similar name is not found

Work through the checklist in [Debugging a non-match](matching.md#debugging-a-non-match): the name percentage,
the parameters of a method (same number and order), claiming by other wrappers, and inherited vs. declared
methods.

### The student's getter is called `isPrice()` or `price()` instead of `getPrice()`

By default, the method is `MISSING`: the name differs by more than a typo. With
`LevenshteinSettings.setGettersSettersAcceptOtherNames(true)`, it is a deviation instead: its structural test
fails, and behavioural tests use it. The types must be exactly the expected ones, see
[Getters and setters with another name](matching.md#getters-and-setters-with-another-name).

### A structural test fails although the behavioural tests pass

Intended: the element `DEVIATES`. The student loses the structural point, not the behavioural ones.

### A structural test fails although only one element is wrong

A test that checks several elements (every [detail level](writing-tests.md#structural-tests) but
`ONE_PER_MEMBER` can generate one) passes only if all of them are correct; its message starts with the number of
correct ones. Choose `DetailLevel.ONE_PER_MEMBER` for one test per element.

### How do I explain the modifiers of my course?

Set a hint per kind of element and modifier, e.g.
`LevenshteinSettings.setModifierHint(ElementKind.ATTRIBUTE, "private", "Attributes are always private.");`. The
report shows it below "missing modifier: private". See [Configuration](writing-tests.md#configuration).

### A structural test fails with "unexpected modifier: ..."

The student's element has a modifier your wrapper does not list, e.g. `static` on an attribute or `final` on a
class. Every modifier that is neither expected, optional nor implicit is a deviation. If the extra modifier is
harmless, mark it as optional with a `?` suffix (`"public", "final?"`). See [Modifiers](matching.md#modifiers).

### Extra members in the student code?

They are ignored. Only an additional *interface* and additional *modifiers* are reported as `DEVIATES`, and, with
`LevenshteinSettings.setRedeclaredAttributesDeviate(true)`, an
[attribute declared again in the subclass](matching.md#an-attribute-declared-again-in-the-subclass).

### Maven reports structural tests as `structure()[3]`

The factory uses `structuralTestFactory`. With `namedStructuralTestFactory`, Maven reports the names that Gradle reports
(`Methods[Car]`). In an exercise that is already on Artemis, this renames the tests; read
[Structural tests by name with Maven](migration.md#structural-tests-by-name-with-maven) first.

### There is no `Attributes[...]` test for one of my classes

A group without wrappers gets no structural test, because it would always pass. `structuralTestFactory(level,
false, wrappers...)` still generates such tests. See [Structural tests](writing-tests.md#structural-tests).

### Generic classes?

Type parameters are not part of the specification; use the erased types.

## Behavioural tests

### The feedback is in German

That is the default. Call `LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH)`, see
[Configuration](writing-tests.md#configuration).

### A setting has no effect

Set `LevenshteinSettings` in a static initializer or `@BeforeAll`, not in a test method or `@BeforeEach`:
`@LevenshteinTest` looks up the attribute wrappers before each test, so a later change does not reach them.

### An array argument arrives as several arguments

`invoke`, `getObj(forceNew, constructorWrapper, args...)` and the other `Object...` methods are varargs. Pass a
single array argument as `(Object) array`, see [Arrays as arguments](writing-tests.md#arrays-as-arguments).

### A getter/setter test fails for an array attribute although the content is right

Arrays are compared by content. If the test fails, the content differs; the message shows the elements. A common
reason is a getter or setter that changes the array itself, e.g. sorts it, see
[Arrays changed in place](writing-tests.md#arrays-changed-in-place). If you
want to require the same object instead, set `LevenshteinSettings.setGettersSettersRequireSameObject(true)`.

### A getter/setter test fails although Expected and Actual look the same

The getter or setter works with a different object (a copy or a new object), and the test requires the very same
one: either `LevenshteinSettings.setGettersSettersRequireSameObject(true)` is set, or the class of the value does
not override `equals` (a `StringBuilder` is compared by its text nevertheless). The block then ends with a hint
saying so. If other cases fail because the content differs, one of them is shown instead. See [Getters and
setters](writing-tests.md#getters-and-setters).

### A getter/setter test passes although the type is wrong

This is intended if attribute, getter and setter consistently have the same other type and the test passes no own
sample values and no setter condition: the test then checks that the getter and setter work, and the structural
tests report the type. See [Getters and setters](writing-tests.md#getters-and-setters).

### How do my own checks get the same failure format?

Throw `Failure.of(methodWrapper)...error()` instead of an AssertJ assertion, see
[Reporting failures](writing-tests.md#reporting-failures).

### Students want partial points for a test with many cases

Artemis weights whole tests. Split the cases into groups with `Failure.caseGroupTestFactory`, which creates one test
per group, see [Partial points with case groups](writing-tests.md#partial-points-with-case-groups).

### How do I require recursion or forbid loops and streams?

Use `assertRecursive()`, `assertUsesStreams()`, `assertNoLoops()` and `assertNoStreams()` of the wrappers. They look
only at how the code is written, so always combine them with a behaviour test, see
[Recursion, loops and streams](writing-tests.md#recursion-loops-and-streams).

### A test fails with a `NullPointerException` although `setValue` set the attribute

Check whether the student's subclass declares the attribute again: its methods then use their own attribute, which
`setValue` does not write by default. With `LevenshteinSettings.setRedeclaredAttributesDeviate(true)` the report of
the class names it, and `setValue` writes both, see
[An attribute declared again in the subclass](matching.md#an-attribute-declared-again-in-the-subclass).

### How do I test a class with only static methods?

Let `getObj` of its wrapper return `newObjWithoutConstructor()`, so that a constructor that throws does not matter, see
[Utility classes](writing-tests.md#utility-classes).

### Results depend on the order of the tests

Before each test, `@LevenshteinTest` gives every class wrapper a new default object and resets student attributes
that are `static` although an instance attribute is expected. It also ends all static mocks (`mockStatic()`), before
and after each test. What still carries over from one test to the next:

* `static final` attributes and the *content* of a static list or map, see [Modifiers](matching.md#modifiers);
* attributes that the test expects to be `static`, and static attributes without a wrapper;
* an object pinned with `setCachedObj(obj)`;
* all state between the dynamic tests of your own `@TestFactory` methods, because JUnit treats a factory like one
  test (the groups of `Failure.caseGroupTestFactory` are reset);
* everything, if `LevenshteinSettings.setNewDefaultObjectPerTest(false)` is set or the test class has no
  `@LevenshteinTest`.

## Limitations

* Thresholds are global per element kind, not per wrapper.
* Records and enums are checked structurally like classes (their implicit superclass is ignored). An enum cannot
  be instantiated, so the `getObj` of its wrapper returns `null` or one of its constants. Record components,
  enum constants, `sealed`/`permits`, generic type parameters and annotations are not verified.
* **JavaFX / EOS exercises are untested.** The framework needs Ares 2 on the test classpath:
  `@LevenshteinTest` composes Ares 2 annotations, and the wrappers call student code through Ares 2's
  `ReflectionTestUtils`. EOS 1.1.0 bundles a fork of Ares 1, and whether it works together with Ares 2 has not
  been checked.
* Method parameter types must match (up to primitive ⇄ wrapper, also as array elements, another numeric type or a
  more general type, see [Types](matching.md#types)); reordered parameters are `MISSING`.
* Mocks (`mock()`, `newObjOverriding`) cannot replace `final` classes or methods, records, enums, sealed
  classes, `static` or `private` methods, or constructors, and an attribute read directly by student code
  bypasses every override. Static methods need `mockStatic()`, which cannot replace constructors, static
  initialisers or classes of the JDK. See [Independent Tests and Mocks](independent-tests.md#limits). For a wrong
  superclass constructor, see
  [A subclass constructor calls a broken superclass constructor](independent-tests.md#a-subclass-constructor-calls-a-broken-superclass-constructor).
