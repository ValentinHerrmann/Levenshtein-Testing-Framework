# Ares 2 Setup in Detail

Why each part of the build templates and of the `test/` folder is there, so you know what you must not remove
when you adapt a template.

The templates [`example-gradle/build.gradle`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-gradle/build.gradle) (Gradle) and
[`example-maven/pom.xml`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-maven/pom.xml) (Maven), together with the `test/` folder, already contain everything
below. Both builds run the same pipeline:

```mermaid
flowchart LR
    A["Compile student code<br/>+ weave Ares aspects"] --> B["Reserved-package<br/>guard"]
    B --> C["Compile tests"]
    C --> D["Run tests with<br/>the Ares agent"]
```

Gradle needs version 9.1+ to run on JDK 25 (8.14 cannot even read the build script); the template ships a
wrapper for 9.8.0.

## 1. Dependencies

Ares must be visible to the student sources (the weaver needs it there) *and* to the
tests. In Maven that is the scope `provided`, *not* `test`: with test scope AspectJ silently weaves nothing.

<details open markdown="1">
<summary><b>Gradle</b></summary>

```groovy
repositories {
    mavenCentral()
}

configurations {
    aresAgent { transitive = false }   // just the agent JAR, see section 2
    // Maven's "provided": Ares is also on the test classpath
    testImplementation.extendsFrom compileOnly
}

dependencies {
    compileOnly "de.tum.cit.ase:ares:2.2.1"
    // the aspect library the weaver applies to the student classes
    aspect "de.tum.cit.ase:ares:2.2.1"
    implementation "org.aspectj:aspectjrt:1.9.25.1"
    aresAgent "de.tum.cit.ase:ares:2.2.1:agent"

    testImplementation(
        "io.github.valentinherrmann:levenshtein-testing-framework:latest.release")
    testImplementation platform("org.junit:junit-bom:6.1.3")
    testImplementation 'org.junit.jupiter:junit-jupiter'
    // only the example's TimeoutControlTest needs it: remove it in an exam
    testImplementation 'org.junit.platform:junit-platform-testkit'
    testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
}
```
</details>

<details markdown="1">
<summary><b>Maven</b></summary>

```xml
<dependency>
    <groupId>de.tum.cit.ase</groupId>
    <artifactId>ares</artifactId>
    <version>2.2.1</version>
    <scope>provided</scope>
</dependency>
<dependency>
    <groupId>org.aspectj</groupId>
    <artifactId>aspectjrt</artifactId>
    <version>1.9.25.1</version>
</dependency>
<dependency>
    <groupId>io.github.valentinherrmann</groupId>
    <artifactId>levenshtein-testing-framework</artifactId>
    <version>[2000.0.0,)</version>
    <scope>test</scope>
</dependency>
```
</details>

## 2. Ares 2 build wiring

Three things: weave the Ares aspects into the compiled student classes, put the
Ares agent where the test JVM can find it, and start the tests with `-javaagent` plus the module flags.

* **Gradle:** the plugin `io.freefair.aspectj.post-compile-weaving` (weaves; it uses the `aspect`
  dependency above), a `Copy` task for the agent and `aspectjrt`, and `jvmArgs` plus `forkEvery = 1` on the
  `test` task. Copy these blocks from [`example-gradle/build.gradle`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-gradle/build.gradle). Two
  details that are easy to miss:
  * `forkEvery = 1` is Gradle's counterpart of Surefire's `reuseForks=false` (see
    [below](#ares-2-behaviour-worth-knowing)).
  * `exclude '**/*$*'` keeps nested classes out of the test run. Surefire skips them by default, Gradle does
    not, and the example's `TimeoutControlTest$TimeoutProbe` deliberately halts its JVM.
* **Maven:** `aspectj-maven-plugin` (weaves), `maven-dependency-plugin` (copies the agent) and Surefire. Copy
  the plugin blocks from [`example-maven/pom.xml`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-maven/pom.xml); they follow the Ares guide
  "[transform an Ares 1 protected project into an Ares 2 protected project](https://ls1intum.github.io/Ares2/instructor/transform-ares-1-into-ares-2/)"
  (Postcompile, Maven).

Both templates also copy `byte-buddy-agent.jar` and load it with a second `-javaagent` option.

### Agent for static mocks

Only [`mockStatic()`](independent-tests.md#staticmock-in-detail) needs the Byte Buddy agent. The jar comes with
Ares, so it is on the test classpath already; copy it in the version that Ares brings.

Gradle, in the task that copies the Ares jars and in the `test` task:

```groovy
tasks.register('copyAresRuntimeJars', Copy) {
    // ... the copies of the Ares agent and aspectjrt
    from(configurations.testRuntimeClasspath.filter { it.name.startsWith('byte-buddy-agent') }) { rename { 'byte-buddy-agent.jar' } }
    into layout.buildDirectory.dir('ares')
}
// jvmArgs of the test task:
"-javaagent:${ares}/byte-buddy-agent.jar".toString(),
```

Maven, as an execution of `maven-dependency-plugin` and in the `argLine` of Surefire:

```xml
<execution>
    <id>copy-byte-buddy-agent</id>
    <phase>process-test-classes</phase>
    <goals>
        <goal>copy-dependencies</goal>
    </goals>
    <configuration>
        <includeGroupIds>net.bytebuddy</includeGroupIds>
        <includeArtifactIds>byte-buddy-agent</includeArtifactIds>
        <stripVersion>true</stripVersion>
        <outputDirectory>${project.build.directory}/ares</outputDirectory>
    </configuration>
</execution>
```

```xml
"-javaagent:${project.build.directory}/ares/byte-buddy-agent.jar"
```

Without the option, the first `mockStatic()` makes the JVM attach the agent itself and print a warning. A future
Java release will forbid this by default. If the agent cannot be attached, `mockStatic()` fails with a message that
names this option.

### Threads of the common pool

Both templates start the test JVM with this option (Gradle: `jvmArgs`, Maven: `argLine`):

```text
-Djava.util.concurrent.ForkJoinPool.common.parallelism=2
```

`CompletableFuture.supplyAsync` and `runAsync` without an executor run in the common pool of the JVM. Its size depends
on the number of CPUs: with one or two CPUs, it runs one task after the other. With the option it runs two tasks at a
time on every machine, so a test gives the same result on your computer and on Artemis. Threads and thread pools that
the student's code creates do not depend on it.

## 3. Reserved-package guard (mandatory)

Student classes in the build output come *before* every dependency
JAR on the test classpath. A student who submits `io/github/valentinherrmann/levenshtein/StructuralLevenshtein.java`
would replace the framework, and with it every structural test. The guard therefore lists the Ares prefixes
**plus** `io/github/valentinherrmann/levenshtein/**`, the instructor test package, `org/junit/**`,
`org/assertj/**` and `org/opentest4j/**`, and fails the build if the student output contains any of them.

* **Gradle:** the task `verifyAresReservedPackages` in `build.gradle`. It runs right after the student code
  is compiled and before the tests are compiled, and fails with the offending class files.
* **Maven:** the antrun execution `verify-ares-reserved-packages-v2` in `example-maven/pom.xml`.

## 4. Security policy and annotations

```java
@LevenshteinTest   // = @Public + @StrictTimeout(5) + @MirrorOutput + StaticStateReset
@Policy(value = "test/SecurityPolicy.yaml",
        withinPath = "classes/org/example/exam")
class ExamTest {
    // @Test, @TestFactory ... (plain JUnit annotations)
}
```

* `@LevenshteinTest` (or `@HiddenLevenshteinTest` plus `@Deadline`) **activates** Ares. A class with
  `@Policy` but without an Ares test-type annotation runs **completely unsupervised**, silently.
* `@Policy` is exam specific and therefore not part of `@LevenshteinTest`. The nearest `@Policy` wins;
  policies are never merged.
* `SecurityPolicy.yaml`: see [`example-gradle/test/SecurityPolicy.yaml`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-gradle/test/SecurityPolicy.yaml)
  (Gradle) or [`example-maven/test/SecurityPolicy.yaml`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-maven/test/SecurityPolicy.yaml) (Maven). The two files
  differ in one line only.
  - Use `JAVA_USING_GRADLE_ARCHUNIT_AND_ASPECTJ` with Gradle and `JAVA_USING_MAVEN_ARCHUNIT_AND_ASPECTJ`
    with Maven. Ares uses it to find the build output. With the Gradle setting Ares reads the `build.gradle`
    of the **working directory** of the test JVM (the project directory, which is Gradle's default); if it
    is not there, every test fails with "Gradle was selected but no Gradle descriptor is present".
  - `withinPath` is `classes/<student/package/path>` for **both** build tools. A path like
    `build/classes/java/main/...` is rejected ("should start with classes or test-classes").
  - `theFollowingClassesAreTestClasses` must list the **exact fully qualified names** of every instructor
    test, helper, constant and wrapper class. Never use a package name there, and never a class students
    can edit.
  - For an exam, normally keep all six permission lists empty. Tasks with files or threads need an entry, see
    [section 5](#5-permissions-for-files-and-threads).
* Use a student package that is not a prefix of your test or wrapper packages.

## 5. Permissions for files and threads

If a task is about files or threads, permit exactly that, and only for the tests of this task:

1. Give the task a student package of its own **next to** the others, e.g. `org.example.exam.files` and
   `org.example.exam.basics`. `withinPath` includes all packages below it, so tests with
   `classes/org/example/exam` would also check the package with the files.
2. Copy `SecurityPolicy.yaml`, e.g. to `test/FilesPolicy.yaml`, and add the permission there. Every policy lists all
   test classes. The other policies stay as they are.
3. Put the tests of the task into a test class of their own:

```java
@LevenshteinTest
@Policy(value = "test/FilesPolicy.yaml", withinPath = "classes/org/example/exam/files")
class ScoreFileTest { ... }
```

`@Policy` also works on a single test method; the policy of the method replaces the one of the class.

### Permission for files

This entry lets the student code read, create and change files in `test/sandbox`, but not delete them:

```yaml
    regardingFileSystemInteractions:
      - onThisPathAndAllPathsBelow: "test/sandbox"
        readAllFiles: true
        overwriteAllFiles: true
        createAllFiles: true
        executeAllFiles: false
        deleteAllFiles: false
```

Set only the flags that the task needs to `true`:

| Student code | Flags |
|---|---|
| `Files.readAllLines`, `Files.readString`, `Files.lines`, `Files.newBufferedReader`, `FileReader`, `FileInputStream`, `new Scanner(path)` | read |
| `Files.write`, `Files.writeString`, also with `CREATE, APPEND` | overwrite |
| `new FileWriter(path)`, also with `true` to append, `new PrintWriter(path)`, `Files.newBufferedWriter(path)` | overwrite + create |
| `Files.createFile`, `Files.createDirectories`, `File.createNewFile` | create |
| `Files.delete`, `Files.deleteIfExists`, `File.delete` | delete |

* The path is relative to the project directory. The folder does not have to exist: the test can create it.
* If only `createAllFiles` is missing, the message for `FileWriter`, `PrintWriter` and `newBufferedWriter` names
  "overwrite" nevertheless.
* Ares always rejects a charset name as an argument of `Scanner`, `PrintWriter` or `InputStreamReader`, such as
  `new Scanner(path, "UTF-8")`: let the task ask for `StandardCharsets.UTF_8`.
* Ares also rejects a `Scanner` or `StringReader` on a text, even in exams without files. Say so in the task.
* Test code needs no permission: it can create, read and delete files itself.

For the tests see [Tests with files](writing-tests.md#tests-with-files).

### Permission for threads

```yaml
    regardingThreadCreations:
      - createTheFollowingNumberOfThreads: 20
        ofThisClass: "*"
```

The number limits the calls in **one test**, including `@BeforeEach`, that start something, not the threads that run
at the same time:

| Student code | Counts as |
|---|---|
| `submit`, `execute`, `schedule`, `supplyAsync`, `runAsync`, `Thread.start` | 1 per call |
| `invokeAll`, `invokeAny` | at least 1 per call |
| `thenCombine`, `thenApplyAsync` | 2 per call |
| `new Thread`, `Executors.newFixedThreadPool`, `Thread.sleep`, `join`, `interrupt`, `shutdown`, `close`, `awaitTermination` | 0, but the entry is needed |
| `thenApply`, `allOf`, locks, `CountDownLatch`, `Semaphore`, `synchronized`, atomics, concurrent collections | 0, also with an empty list |

* Choose the number from the test that starts the most tasks, and leave room for other solutions: one that calls
  `submit` for each of 30 tasks needs 30.
* `parallelStream()`, `parallel()` and `Thread.startVirtualThread` are rejected with this entry, too. Say so in the
  task, and let students use an `ExecutorService`, a `CompletableFuture` or a `Thread`.
* Threads that the test itself starts do not count.

For the tests see [Tests with threads](writing-tests.md#tests-with-threads).

## Ares 2 behaviour worth knowing

* **Endless loops end the JVM.** On a timeout, Ares 2 interrupts the student code. An endless loop does not react to
  that, so Ares halts the test JVM with exit code 124. Start a fresh JVM per test class (Surefire
  `reuseForks=false`, Gradle `forkEvery = 1`, as in the templates), so only the tests of the affected class
  are lost: all of them with Maven, those that have not finished with Gradle. Keep tests that might loop in their own
  classes.
* **Some waiting code ends as a normal failure.** `Future.get()`, `Thread.join()`, `await()`, `acquire()` and
  `Thread.sleep` stop when they are interrupted: the test fails with "execution timed out after 5 s", and the other
  tests of the class run. `CompletableFuture.join()`, `lock()`, waiting for `synchronized` and the end of a
  `try (ExecutorService ...)` block do not stop, and neither does code that catches the `InterruptedException` and goes
  on: the JVM is halted as for a loop.
* **Thread operations need a permission.** Without an entry in `regardingThreadCreations`, student code is not
  permitted to start threads or to call `Thread.sleep`, see [Permission for threads](#permission-for-threads).
* **Static analysis looks at everything below `withinPath`.** A single forbidden call anywhere in these student classes
  (e.g. `Thread.sleep`, file access) fails *every* supervised test with this `withinPath`, not only the one that runs
  the code.
  (If the policy permits some file access, as the example's does for `allowed.txt`, the static analysis
  leaves file access to the runtime layer; with empty permission lists, as in an exam, it rejects up front.)
* **No negative package rules.** Ares 1's `@BlacklistPackage("java.util.stream.*")` has no Ares 2
  counterpart (`java.*` is always permitted). If an exam must forbid streams, use
  `assertNoStreams()`, see [Recursion, loops and streams](writing-tests.md#recursion-loops-and-streams).
* **`*_INSTRUMENTATION` modes are not usable with Ares 2.2.1**: the agent fails to transform student
  classes that declare records.
* The examples contain self-checks that fail if the sandbox is not active (for example when the weaving
  is missing):
  [`SecurityControlTest`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-maven/test/io/github/valentinherrmann/example/tests/SecurityControlTest.java)
  (permitted/forbidden file read) and
  [`TimeoutControlTest`](https://github.com/ValentinHerrmann/Levenshtein-Testing-Framework/blob/main/example-maven/test/io/github/valentinherrmann/example/tests/TimeoutControlTest.java)
  (deadline). They need the `SandboxControl` class in the student sources, so do not copy them into a
  real exam. Use them to validate your setup once. The same holds for `CodeCheckControlTest` with
  `CodeCheckControl`, which checks that `assertNoLoops()`, `assertPassesToSuper()` and the like read the woven class
  files correctly.
