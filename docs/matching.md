# How Matching Works

How a wrapper finds the student's element and grades it as `EXACT`, `DEVIATES` or `MISSING`.

**In short**

* A name matches if at most **20 %** (default) of the longer name differs (Levenshtein distance). The closest
  name wins.
* `int`/`Integer`, two numeric types (`int`/`long`/`double`, ...), arrays of a primitive type and its wrapper
  (`int[]`/`Integer[]`) and a more general type (`Object` for `String`) **deviate**; other types do not match.
* Methods are found by name **and** parameters; return type and modifiers are only graded afterwards.
* Optionally, a getter or setter is also found under
  [another common name](#getters-and-setters-with-another-name), e.g. `isPrice()` for `getPrice()`.
* Every missing or unexpected modifier **deviates**; a `?` suffix makes a modifier optional.
* Every part is `EXACT`, `DEVIATES` or `MISSING`; the **worst** part is the verdict.
* `DEVIATES` fails the structural test, but behavioural tests still run on the student's element.

The rest of this page is the reference for each kind of element; use the table of contents to jump to one.

## The big picture

Every wrapper has **parts**. Each part is judged on its own as `EXACT`, `DEVIATES` or `MISSING`, and the
verdict of the wrapper is the **worst** part (`MISSING` beats `DEVIATES` beats `EXACT`).

| State | Meaning | Examples |
|---|---|---|
| `EXACT` | Matches the specification | `price` / `price` |
| `DEVIATES` | Found with small differences; the structural test fails, behavioural tests use the actual element | `calculateCost` / `calculateCots`, `int` / `Integer`, `protected` instead of `public`, inherited indirectly, additional interface, any missing or unexpected modifier, `getPrice` / `isPrice` (only with [other names](#getters-and-setters-with-another-name)) |
| `MISSING` | Not found or not usable as specified; the structural test and every behavioural test that needs it fail | name too different, `String` vs. `int` |

(`UNCHECKED` is an internal "not looked up yet" state. It never wins an aggregation and is never shown.)

A lookup always has **two phases**, and the order matters:

1. **Find one candidate element.** Only the *identifying* parts take part: the name and, for methods and
   constructors, the parameter types. If nothing qualifies, the wrapper is `MISSING` and stops here.
2. **Judge the other parts of that candidate.** Return type, modifiers, superclass and so on only *grade*
   the element that phase 1 picked. They never make the framework pick a different one.

| Wrapper | Identifying (phase 1) | Only graded (phase 2) |
|---|---|---|
| `AttributeWrapper` | name | type, modifiers |
| `MethodWrapper` | name **and** parameter types | return type, modifiers |
| `ConstructorWrapper` | parameter types (a constructor has no name) | modifiers |
| `ClassWrapper` | name (within the expected package) | modifiers, superclass, interfaces |

So a method with the right name and parameters but the wrong return type is found, and reported as a
return-type problem. It is not reported as a missing method.

### A found element with another type

An element whose type does not match stays `MISSING`: behavioural tests cannot use it. Its structural
report still shows it as a `DEVIATION` with the student's signature and the line "type does not match: tests
that need the expected type fail", so the student sees what to change. This covers an attribute with another type
(e.g. `ArrayList<String>` for `String[]`, `long[]` for `int[]`), a method with another return type,
and, if nothing else qualifies, the closest method by name with other parameter types or a constructor with
as many parameters but other types. Such a method must have the expected name or the expected number of
parameters (a setter is not the getter with another type). A method that another `MethodWrapper` of the class
accepts, or whose name it expects exactly, is left to that one, unless this wrapper expects exactly its name,
too, and the other does not accept it. Elements that are not found at all are still reported as `MISSING`.

The only exception is `testGettersSetters` without own sample values and without setter condition: if attribute,
getter and setter consistently have the same other type, it runs with values of that type, see
[Getters and setters](writing-tests.md#getters-and-setters). The structural tests of these elements still fail.

### The closest name of a missing element

A missing attribute or method is reported with the closest name in the student's class, if there is one:

```text
❌ MISSING in Car ❌
Other tests that need this element fail as well.
Expect:	public double getPrice()
Closest:	isPrice() (38 % of the name differs, up to 20 % counts as a typo)
```

The line names an element that would have been found if only its name were closer:

* It is declared in the class, not synthetic or a bridge method, and its types match (attribute type, or
  parameter and return types).
* No other wrapper of the class accepts it (by name; a method by name and parameters), and no other
  `MethodWrapper` expects exactly its name.
* At most **50 %** of the name differs. This limit is not configurable. The closest name wins, ties
  alphabetically.

The percentage is rounded up to a whole number, so it never looks as if it were within the threshold. Classes
and constructors get no such line.

Each wrapper looks up its element **once**, on first use, inside a supervised test. Only members *declared in
the class itself* are considered, not inherited ones (see [Methods](#methods)).

## Name matching

A name matches when its deviation is within the threshold. The deviation is the Levenshtein distance
(number of single-character inserts, deletes and replacements) as a percentage of the **longer** name:

```text
distance * 100 / max(expected.length(), actual.length())  <=  threshold
```

| Expected | Actual | Deviation | At 20 % |
|---|---|---|---|
| `price` | `pric` | 20.0 % | `DEVIATES` |
| `calculateCost` | `calculateCots` | 15.4 % | `DEVIATES` |
| `myCar` | `MyCar` | 20.0 % | `DEVIATES` |
| `start` | `strat` | 40.0 % (a swap is two edits) | `MISSING` |
| `Car` | `car` | 33.3 % (a case slip is one edit) | `MISSING` |

* The default is 20 %, separately for classes, methods and attributes. Change it with
  [`LevenshteinSettings`](writing-tests.md#configuration).
* Short names tolerate fewer typos: at 20 %, a name of 4 characters or less tolerates no edit at all, and
  a name needs 5 characters per allowed edit.
* If several candidates qualify, the one with the **smallest distance** wins. A tie is broken by the other
  identifying parts, then alphabetically (details per element below).
* An exact name always wins and is never compared with the others.

## Types

One rule holds for the types of attributes, the return types of methods and the parameter types of methods and
constructors, in this order, first hit wins:

| Expected → actual | Verdict | Example |
|---|---|---|
| the same type | `EXACT` | `double` → `double` |
| primitive ⇄ its wrapper | `DEVIATES` | `int` → `Integer`, `Integer` → `int` |
| another numeric type, wider or narrower | `DEVIATES` | `int` → `long`, `long` → `int`, `double` → `int` |
| array of a primitive type ⇄ array of its wrapper, also nested | `DEVIATES` | `boolean[]` → `Boolean[]`, `Integer[][]` → `int[][]` |
| a more general type: a superclass or interface of the expected type (for a primitive type: of its wrapper) | `DEVIATES` | `String` → `Object`, `double` → `Object`, `int` → `Number` |
| anything else, also a more specific type | `MISSING` | `String` → `int`, `boolean` → `int`, `int[]` → `long[]`, `Player` → `Forward` |

Numeric types (`byte`, `short`, `char`, `int`, `long`, `float`, `double` and their wrappers) deviate in
both directions; `boolean` never mixes with them. A varargs parameter is an array: `int...` is the same type as
`int[]`. For parameters, the types also decide which method or constructor is used, see
[How the candidate is chosen](#how-the-candidate-is-chosen).

### How values are converted

Behavioural tests convert values to the student's type: `setValue` writes `2.5` into a `float` field,
`invoke(2.5)` passes `2.5f` to a `float` parameter, and `testGettersSetters` generates values that fit it. A value
that does not fit fails with a readable message instead of being changed: an integral type (`int`, `long`, `short`,
`byte`, `char`) only takes a whole number within its range (`2.5` → `int` and `200` → `byte` fail, `65` → `char` is
`'A'`), and a `float` takes every `double` that does not overflow it.

If the student's type is **more general**, a value gets the expected type instead: `invoke(5)` for an expected
`double` passes `5.0` to an `Object` parameter, as it would to a `double` parameter. Results and attribute values
are converted to the expected type; a value of another type (e.g. a `String` in an `Object` attribute where a
`double` is expected) fails with a readable message.

### Arrays of the wrapper type

If the student uses `Boolean[]` where `boolean[]` is expected, or the other way round, every array is copied into
an array of the other type, also a nested one:

* Arguments and `setValue` pass a copy in the student's type; results and `getValue` return a copy in the expected
  type. `null` instead of an array stays `null`.
* After a call, also one that throws, the elements that the call changed are copied back into the array of the test.
  So a test sees that a method sorts its argument in place, or that it changes an array it should not change.
* One array passed for several parameters of the same type stays one array. If the types differ (`Integer[]` and
  `int[]`), the student's code gets different arrays, and the changes of all of them are copied back.
* A `null` element has no primitive value. It fails with a readable message, e.g. "Argument 1 ([1, null]) does
  not fit the parameter type int[] of ...".

After the call, a converted array and the array of the test are different objects: a later change of one is not
visible in the other. The same holds for the inner arrays of a nested array that the call changed. A test that is
about copies of arrays therefore first asserts the actual type:

```java
assertThat(stage.constructor().getActualParamTypes()[0]).isEqualTo(boolean[].class);
```

`getActualParamTypes()` exists for constructors and methods. The actual return type of a getter is available by
reflection (the test method declares `throws NoSuchMethodException`):

```java
stage.getSpotlights().verifyExistence(true); // a missing getter fails with the usual message
Method getter = stage.getClazz().getDeclaredMethod(stage.getSpotlights().getActualName());
assertThat(getter.getReturnType()).isEqualTo(boolean[].class);
```

## Modifiers

Modifiers are graded after the element was found. They never decide *which* element is picked. Every
difference from the specified modifiers makes the structural test fail, but never makes the element
`MISSING`: behavioural tests go on with the student's element.

| Situation | Verdict | Behavioural tests |
|---|---|---|
| all expected modifiers present, nothing else | `EXACT` | |
| an expected modifier is missing (`static`, `public`, `final`, `abstract`, ...) | `DEVIATES`, "missing modifier: ..." | a method or attribute that should be `static` is used on the default object (or the object passed in), see [Members that are expected to be `static`](independent-tests.md#members-that-are-expected-to-be-static) |
| the element has a modifier that is neither expected, optional nor implicit (`static`, `final`, `abstract`, `synchronized`, `transient`, `volatile`, `native`, `interface`) | `DEVIATES`, "unexpected modifier: ..." | run with the element as it is, see below |
| no modifier expected, but the element is `public`, `protected` or `private` | `DEVIATES` (no modifier means package-private) | |

A different **visibility** is reported as the missing expected visibility only, never as an unexpected
modifier. If the specification contains other modifiers (required or optional) but no visibility, the
visibility is not checked; only a specification without any modifier means package-private.

**Optional modifiers.** A `?` suffix marks a modifier that may be present or not, e.g. a utility class that
may be `final`:

```java
super("SetlistTools", BASE_PACKAGE, "public", "final?");
```

Optional modifiers are not shown in the expected signature. A visibility cannot be optional (`"public?"`
throws), and a modifier cannot be both required and optional.

**Implicit modifiers** are never reported as unexpected:

| Element | Implicit |
|---|---|
| interface (also annotation) | `abstract`; `static` if nested |
| method of an interface | `abstract` (and `public`); a `static` interface method must be expected `static` |
| attribute of an interface | `static final` (and `public`) |
| enum | `final` (or `abstract` if a constant has a body); `static` if nested |
| enum constant | `static final` (and `public`) |
| record | `final`; `static` if nested. Its component attributes are `final` |
| type declared in an interface | `static` (and `public`) |
| anything | `strictfp` (no effect since Java 17, not detectable) |

A modifier written out explicitly although it is implicit (e.g. `public abstract` on an interface method)
compiles to the same class file and cannot be told apart.

**How behavioural tests deal with unexpected modifiers:**

* **`static` attribute** (e.g. SE01E03: `private static boolean[] spotlights` instead of an instance
  attribute): the state is shared by all objects. Within one test this stays visible on purpose. Before each
  test, `@LevenshteinTest`/`@HiddenLevenshteinTest` reset the attribute to the value it had after the class was
  initialised (`StaticStateReset`), so results do not depend on the order of the tests. Arrays are copied
  deeply; other objects (e.g. lists) are restored by reference, so their content is not reset. `static final`
  attributes cannot be reset, and an attribute that any wrapper expects to be `static` is never reset.
  Strictly, the restored value is the one the attribute had when a wrapper first reported it (all wrappers are
  looked up before the first test); if student code changed it earlier, that value is restored.
  Because the lookups run before each test, configure `LevenshteinSettings` in a static initializer or
  `@BeforeAll`, not inside a test method.
* **`static` method:** called without an object.
* **`abstract` class:** objects are created through a generated subclass, as for expected abstract classes.
  That also works if the class is not `public` or its constructor has no visibility.
* **`final` attribute:** `setValue` fails with a message; reading works.
* **nested class with a different `static`:** an inner (non-static) class where a `static` nested class is
  expected still works: its constructors get an object of the outer class as hidden first argument (one per
  class wrapper, shared by all its inner objects).

**What the student sees.** A modifier deviation adds one line per kind (missing, unexpected) to the
`DEVIATION` message of a member or a class. Below a missing modifier, the report shows your explanation as
`Hint: ...` if you set one with [`setModifierHint`](writing-tests.md#configuration). `interface` gets no
line: the `Expect:` and `Actual:` lines of a class show it.

```text
⚠️ DEVIATION in FestivalStage ⚠️
The structural test fails because of this. Other tests that need this element use the actual element.
Expect:	private boolean[] spotlights
Actual:	private static boolean[] spotlights
unexpected modifier: static
```

In your own code, `wrapper.getMissingModifiers()` and `wrapper.getUnexpectedModifiers()` return the same
keywords as lists (after the element was looked up).

**The `IGNORE` mode.** `LevenshteinSettings.setUnexpectedModifiers(UnexpectedModifiers.IGNORE)` relaxes the
check: only an unexpected `static` of attributes and methods is reported, and a missing expected `static` makes
the element `MISSING`. Implicit modifiers such as the `static` of enum constants, and bits that are no modifiers
such as varargs, are not reported in this mode either. Use it for exercises written before modifiers were checked
strictly.

An unknown modifier in the specification (a typo) throws `IllegalArgumentException` when the wrapper is
created.

## Attributes

1. **Exact:** a field with exactly this name, declared in the class.
2. **Otherwise** the closest field within the attribute threshold. Synthetic fields are ignored, and so are
   fields whose name another attribute wrapper of the same class expects ([claiming](#claiming)).
3. The **type** and the **modifiers** of the found field are graded.

| Expected | Student | Verdict |
|---|---|---|
| `private double price` | `private double prize` | `DEVIATES` (name) |
| `private long count` | `private int count` | `DEVIATES` (numeric) |
| `private String label` | `private Object label` | `DEVIATES` (more general) |
| `private boolean[] flags` | `private Boolean[] flags` | `DEVIATES` (array of the wrapper type) |
| `private int count` | `private boolean count` | `MISSING` (type) |

## Methods

A method is identified by its **name and its parameter types together**. This is what makes overloads
(`calculateCost()` and `calculateCost(int)`) work.

### How the candidate is chosen

```mermaid
flowchart TD
    B{"Exact name and<br/>parameters exist?"} -- yes --> X[/"name EXACT<br/>parameters EXACT"/]
    B -- no --> D{"Candidate found?<br/>(rules below)"}
    D -- no --> A{"Getter or setter under<br/>another common name?"}
    A -- yes --> F
    A -- no --> M[/"MISSING"/]
    D -- yes --> F[/"closest candidate<br/>DEVIATES"/]
    X --> G["Grade return type and modifiers<br/>Verdict = worst part"]
    F --> G
```

A **candidate** is a method declared in the class that

- is not synthetic or a bridge method,
- is not [claimed](#claiming) by another `MethodWrapper` of the class,
- has a name within the method threshold,
- has matching parameters: the same number, in the same order, and each type equal or deviating by the
  [type rule](#types):

| Expected | Student | Parameters |
|---|---|---|
| `(int)` | `(int)` | `EXACT` |
| `(int)` | `(Integer)` | `DEVIATES` |
| `(int)` | `(long)` | `DEVIATES` |
| `(int[])` | `(Integer[])` | `DEVIATES` |
| `(Forward)` | `(Object)` | `DEVIATES` (more general) |
| `(Player)` | `(Forward)` | not a candidate (more specific) |
| `(int, String)` | `(String, int)` | not a candidate (swapped) |
| `(int, int)` | `(int, int, int)` or `(int)` | not a candidate (count) |

The **closest** candidate wins: smallest name distance, then closest parameters (identical, then
primitive/wrapper, then numeric), then alphabetical name.

A candidate with an array of the other element type or a more general parameter is only used if there is no other
one: for an expected `transfer(Forward)`, the misspelt `transfr(Forward)` wins over `transfer(Object)`. Among such
candidates the same order applies; an array of the other element type is closer than a more general type, and the
least general type is the closest (`Player` before `Object` for `Forward`, if `Forward extends Player`).

### Getters and setters with another name

This is **off by default**. With
`LevenshteinSettings.setGettersSettersAcceptOtherNames(true)`, an expected getter or setter for which there is no
[candidate](#how-the-candidate-is-chosen) by name may be found under another common name of the same attribute.
It is one setting for all method wrappers.

| Expected | Also found as |
|---|---|
| `double getPrice()` | `price()`, `isPrice()` |
| `boolean isOpen()` | `open()`, `getOpen()` |
| `void setPrice(double)` | `price(double)` |

The method is only taken if all of these hold:

* The expected method is a getter (`get...` or `is...`, no parameters, a result) or a setter (`set...`, one
  parameter, `void`), and the rest of its name does not start with a lower-case letter (`issue()`, `settle(int)`
  and `getaway()` are neither).
* The student's method has one of the names above, or the expected name in another case (`setx(int)` for
  `setX(int)`); upper and lower case do not matter.
* Its parameter and return types are **exactly** the expected ones. Another name together with another type stays
  `MISSING`.
* It is declared in the class, and no other `MethodWrapper` of the class accepts it (by name and parameters) or
  expects exactly its name.
* Exactly one method qualifies: with both `isPrice()` and `price()`, `getPrice()` stays `MISSING`.

The method is then used like a misspelt one: its name `DEVIATES`, the structural test fails and reports it, and
behavioural tests (`invoke`, `testGettersSetters`, mocks) run on it. A method that is found by its name, also
with a typo, always comes first.

If the exercise expects an action with the signature of a getter or setter (e.g. `boolean open()` next to
`isOpen()`), declare a wrapper for it as well: a method that another wrapper expects is not used.

### Overloads

Overloads are told apart by their parameters, so each overload gets its own wrapper:

```java
// calculateCost()
calculateCost = new MethodWrapper<>(this, "calculateCost", double.class,
        "public");
// calculateCost(int)
calculateCostYears = new MethodWrapper<>(this, "calculateCost", double.class,
        new Class<?>[]{int.class}, "public");
```

Suppose the student wrote `calculateCost()` correctly but misspelled the overload as `calculateCots(int)`:

* The `()` wrapper finds `calculateCost()` exactly: `EXACT`.
* The `(int)` wrapper finds no `calculateCost(int)`, so it looks for a candidate. `calculateCost()` has the
  wrong number of parameters and is not a candidate. `calculateCots(int)` is (15.4 %). Result: `DEVIATES`.

### Claiming

A method that another `MethodWrapper` of the same class expects **exactly** (same name and parameter types)
is *claimed* and is never offered as a candidate to the other wrappers. Without this, a missing method
would silently be replaced by a similarly named one:

```text
wrappers:  getMinSpeed()  getMaxSpeed()
student:   getMinSpeed()

getMinSpeed  ->  EXACT
getMaxSpeed  ->  MISSING  (getMinSpeed is only 18.2 % away,
                           but it belongs to the other wrapper)
```

A method with an array of the other element type or a more general parameter is also not offered to a wrapper if
another wrapper expects its name and its parameters match there: with wrappers for `getMinSpeed(int[])` and
`getMaxSpeed(int[])`, a student's `getMinSpeed(Integer[])` is only found by the first one.

Attribute wrappers claim by name in the same way.

### Return type and modifiers

After the method was picked, its return type is graded like any [type](#types) and its modifiers like any
other [modifiers](#modifiers). `void` is just another return type:

| Expected | Student's method | Verdict |
|---|---|---|
| `public int getCount()` | `public long getCount()` | `DEVIATES` (wider) |
| `public double getPrice()` | `public int getPrice()` | `DEVIATES` (narrower) |
| `public int getCount()` | `public String getCount()` | `MISSING` |
| `public void util()` | `public static void util()` | `DEVIATES` (unexpected `static`) |
| `public static void util()` | `public void util()` | `DEVIATES` (`static` missing; called on the default object) |
| `public void play()` | `public synchronized void play()` | `DEVIATES` (unexpected `synchronized`) |
| `public void packagePrivate()` | `void packagePrivate()` | `DEVIATES` (weaker visibility) |

### Inherited methods are not found

Only methods **declared in the class itself** are looked at. A method the student inherits from a superclass
is not found by the wrapper of the subclass:

```text
class Base  { public void inheritedOnly() }
class Garage extends Base

MethodWrapper "inheritedOnly" on the Garage wrapper  ->  MISSING
```

Put the wrapper on the wrapper of the class that declares the method, and let the subclass wrapper point to
it as its superclass wrapper (see [Inheritance and interfaces](writing-tests.md#inheritance-and-interfaces)).
This is also why the superclass is checked separately.

## Constructors

A constructor has no name, so only its **parameter types** identify it. There is no distance measure:

1. **Exact:** the declared constructor with exactly these parameter types (any visibility).
2. **Otherwise** the closest non-synthetic constructor whose parameters match by the
   [type rule](#types) (identical, then primitive/wrapper, then numeric, then an array of the other element
   type, then the least general type; the first declared one if several are equally close): `DEVIATES`.
3. **Otherwise** `MISSING`.
4. The modifiers of the found constructor are graded (a `protected` constructor where `public` was expected is
   `DEVIATES`).

Student has `Garage(int, String)` and `Garage(Integer)`:

| Expected | Verdict | Found |
|---|---|---|
| `(int, String)` | `EXACT` | `Garage(int, String)` |
| `(Integer, String)` | `DEVIATES` | `Garage(int, String)` |
| `(int)` | `DEVIATES` | `Garage(Integer)` |
| `(long)` | `DEVIATES` | `Garage(Integer)` |
| `(boolean)`, `(String, int)`, `()` | `MISSING` | |

Constructors are *not* claimed. If your wrappers expect both `(int)` and `(Integer)` and the student wrote
only one of them, both wrappers resolve to that constructor.

## Classes

A class wrapper finds the student's class by name inside the expected package:

1. **Exact:** the class `package.Name` is loaded **without initialisation**, so student static initialisers
   never run during the structural check.
2. **Otherwise** the closest class within the class threshold (ties alphabetically). Looked at are:
   * the compiled classes of that package,
   * generated spellings of the name: plural/singular, other case of the first letter, one character
     removed, two neighbouring characters swapped.

   Nested classes (`Outer$Inner`) are ignored unless a nested class was expected. A case slip such as
   `vehicle` for `Vehicle` (14.3 %) is found, `car` for `Car` (33.3 %) is not.
3. The **modifiers**, **superclass** and **interfaces** of the found class are graded.

### Superclass

| Expected | Student's class | Verdict |
|---|---|---|
| the class found by the superclass wrapper | extends exactly that class | `EXACT` |
| the class found by the superclass wrapper | extends it **indirectly** (`Leaf extends Mid extends Base`, expected `Base`) | `DEVIATES` |
| no superclass (`null`) | extends something other than `Object` | `DEVIATES` |
| a superclass | extends something unrelated, or only `Object` | `MISSING` |

A record extends `java.lang.Record` and an enum `java.lang.Enum` implicitly. Like `Object`, these count as
**no superclass**, so a record or enum wrapper expects `null` as its superclass.

The superclass is compared by the **class the superclass wrapper found**. If the student misspelled the
name of the superclass, the superclass wrapper reports `DEVIATES` for itself, while the subclass is still
`EXACT` here.

### Interfaces

The expected interfaces are compared by the classes their wrappers found:

| Situation | Verdict |
|---|---|
| exactly the expected interfaces | `EXACT` |
| an expected interface is implemented only indirectly (through the superclass or another interface) | `DEVIATES` |
| the student implements an **additional** interface | `DEVIATES` |
| an expected interface is not implemented at all | `MISSING` |

Extra *members* (fields, methods) in the student's class are ignored, except for an
[attribute declared again](#an-attribute-declared-again-in-the-subclass) if that setting is on; only an extra
interface is reported.

A class is usable in behavioural tests as soon as it has been **found**, even if its superclass or
interfaces deviate.

A found class with a `MISSING` superclass or interface is reported as `DEVIATION` with its signature and one
line per missing part (`missing superclass: Base`, `missing interface: Drivable`). Its verdict stays
`MISSING`, so scores do not change.

### An attribute declared again in the subclass

A student's subclass may declare an attribute that it already inherits, e.g. `items` in `Shop extends Storage`. The
class then has two attributes of that name: the methods of `Shop` use their own, the ones of `Storage` the inherited
one. By default this is ignored like every extra member. With
`LevenshteinSettings.setRedeclaredAttributesDeviate(true)` it is a deviation of the subclass:

```text
⚠️ DEVIATION ⚠️ in package org.example.exam
The structural test fails because of this. Other tests that need this class use the actual class.
Expect:	public class Shop extends Storage
Actual:	public class Shop extends Storage
attribute declared again: items (already in superclass Storage)
```

* The superclass must be given as a wrapper with attribute wrappers; its superclass wrappers count too. The name is
  that of the attribute found in the superclass. Its visibility, type and `static` do not matter.
* Nothing is reported if an attribute wrapper of the subclass accepts that name, or if the student's class does not
  extend the class with the attribute. A class without a wrapper is not checked.
* `setValue` of the superclass's attribute wrapper also writes the attributes that declare it again in the classes of
  the object, if they have the same type and are neither `static` nor `final`. Both get the same value, so changes to
  an array are visible through both.
* `getValue` reads the superclass attribute only. A method that *replaces* the value of its own attribute does not
  change what the test reads.
* Do not switch the setting on if the specification expects an attribute of the same name in **both** classes:
  `setValue` of the superclass wrapper would overwrite the subclass attribute.
* A private attribute of the superclass is not visible in the subclass, so an attribute of the same name there can be
  correct Java, e.g. a helper with another meaning. It is reported and written all the same.

## From verdict to tests

| Verdict | Structural test | Behavioural call (`invoke`, `getValue`, ...) |
|---|---|---|
| `EXACT` | passes | works |
| `DEVIATES` | **fails** with a `DEVIATION` message | **works**, on the student's actual element |
| `MISSING` | **fails** with a `MISSING` message | **fails**: "... is not implemented as expected. See structural Tests" (one exception: [another type](#a-found-element-with-another-type)) |

So a student with one typo loses the structural point once and still gets every behavioural point. A student
who is missing a method loses the structural point and every behavioural test that needs that method. See
[Writing Tests](writing-tests.md) for how to build both kinds of tests.

## Debugging a non-match

If a wrapper reports `MISSING` although the student "obviously" has the element:

1. **Name.** Compute `distance * 100 / maxLength` and compare it with the threshold. Remember that a swap of
   two letters is two edits. For attributes and methods the report shows this percentage in its
   [`Closest:` line](#the-closest-name-of-a-missing-element). A getter or setter under another common name is only
   found [if the setting allows it](#getters-and-setters-with-another-name).
2. **Parameters (methods and constructors).** Same number of parameters? Same order? A `String` where you
   expect an `int` makes it a different method; `long` or `Object` for `int` and `Integer[]` for `int[]` only
   deviate. A more specific type (`Forward` for `Player`) does not match.
3. **Claiming.** Does another wrapper of the same class expect this exact signature (or, for attributes,
   this exact name)? Then it is not available to this wrapper.
4. **Declared in this class?** An inherited method belongs to the wrapper of the class that declares it.
5. **Modifiers.** Modifiers never make an element `MISSING` (unless `UnexpectedModifiers.IGNORE` is set: then
   a missing `static` does).
6. **Type.** Numeric types deviate into each other, and so do a more general type and an array of the wrapper
   type; `boolean`, `String`, arrays of another number type (`long[]` for `int[]`) and other unrelated types are
   `MISSING`.
