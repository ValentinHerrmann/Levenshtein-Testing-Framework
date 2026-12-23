package io.github.valentinherrmann.levenshtein;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.ClassModel;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Reading the class files of the student's code.
 */
class StudentCodeTest {

    private static final String PKG = "io.github.valentinherrmann.levenshtein.fixtures.";

    @Test
    void classOutsideOfAFolderIsAnErrorInTheTest() {
        for (Class<?> c : List.of(String.class, Test.class, int.class)) {
            assertThatThrownBy(() -> StudentCode.of(c)).isExactlyInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("The class file of " + c.getName() + " is not in a class path folder");
        }
    }

    @Test
    void brokenClassFileIsNamed(@TempDir Path folder) throws Exception {
        Path copy = copyDefaultPackageFixture(folder);
        Path broken = Files.createDirectory(folder.resolve("band")).resolve("Broken.class");
        Files.write(broken, new byte[] {1, 2});

        assertThat(copy).exists();
        try (URLClassLoader loader = loaderOf(folder)) {
            Class<?> c = Class.forName("DefaultPackageFixture", false, loader);
            assertThatThrownBy(() -> StudentCode.of(c)).isExactlyInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(broken.toString()).hasCauseInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void unreadableFolderIsAnErrorInTheTest(@TempDir Path folder) throws Exception {
        copyDefaultPackageFixture(folder);
        Files.createDirectory(folder.resolve("Folder.class")); // reading it as a file fails

        try (URLClassLoader loader = loaderOf(folder)) {
            Class<?> c = Class.forName("DefaultPackageFixture", false, loader);
            assertThatThrownBy(() -> StudentCode.of(c)).isExactlyInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("cannot be read").hasCauseInstanceOf(IOException.class);
        }
    }

    @Test
    void onlyClassFilesOfTheFolderAreRead(@TempDir Path folder) throws Exception {
        copyDefaultPackageFixture(folder);
        Files.writeString(folder.resolve("notes.txt"), "no class");

        try (URLClassLoader loader = loaderOf(folder)) {
            StudentCode code = StudentCode.of(Class.forName("DefaultPackageFixture", false, loader));
            assertThat(names(code)).containsExactly("DefaultPackageFixture");
        }
    }

    @Test
    void classesOfAllPackagesAreFoundAndSorted() throws Exception {
        StudentCode code = StudentCode.of(Class.forName("DefaultPackageFixture"));

        assertThat(names(code)).isSorted().contains("DefaultPackageFixture",
                (PKG + "CodeNode").replace('.', '/'), (PKG + "CodeFixtures$Steps").replace('.', '/'),
                (PKG + "band.CodeStepper").replace('.', '/'));
        assertThat(names(StudentCode.of(type("band.CodeStepper")))).isEqualTo(names(code));
        assertThat(code.model(type("CodeFixtures$Steps")).thisClass().asInternalName())
                .isEqualTo((PKG + "CodeFixtures$Steps").replace('.', '/'));
        assertThat(code.model(String.class)).isNull();
    }

    @Test
    void subtypesAreFoundThroughClassesAndInterfaces() throws Exception {
        StudentCode code = StudentCode.of(type("CodeNode"));

        assertThat(isSubtype(code, "CodeNode", "CodeNode")).isTrue();
        assertThat(isSubtype(code, "CodeNode", "CodeElement")).isTrue();
        assertThat(isSubtype(code, "band.CodeStepper", "CodeFixtures$Steps")).isTrue();
        assertThat(isSubtype(code, "CodeNoRecursion", "CodeSizeBase")).isTrue();
        assertThat(isSubtype(code, "CodeInheritingWorker", "CodeInheritedTask")).isTrue();
        assertThat(isSubtype(code, "CodeElement", "CodeNode")).isFalse();
        assertThat(isSubtype(code, "CodeEnd", "CodeNode")).isFalse();
        assertThat(code.isSubtype(StudentCode.internalName(type("CodeNode")), "java/lang/Object")).isTrue();
    }

    @Test
    void methodsAreFoundByNameAndTypes() throws Exception {
        Class<?> c = type("CodeRecursion");
        ClassModel model = StudentCode.of(c).model(c);
        String text = StudentCode.descriptor(c.getDeclaredMethod("overload", String.class));

        assertThat(text).isEqualTo("(Ljava/lang/String;)I");
        assertThat(StudentCode.method(model, "overload", text).methodType().stringValue()).isEqualTo(text);
        assertThat(StudentCode.method(model, "overload", "(Ljava/lang/String;)V")).isNull();
        assertThat(StudentCode.method(model, "overlod", text)).isNull();
        assertThat(StudentCode.descriptor(type("CodeUsed").getDeclaredConstructor(int.class))).isEqualTo("(I)V");
    }

    private static boolean isSubtype(StudentCode code, String sub, String type) throws ClassNotFoundException {
        return code.isSubtype(StudentCode.internalName(type(sub)), StudentCode.internalName(type(type)));
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(PKG + name, false, StudentCodeTest.class.getClassLoader());
    }

    private static List<String> names(StudentCode code) {
        List<String> names = new ArrayList<>();
        code.models().forEach(m -> names.add(m.thisClass().asInternalName()));
        return names;
    }

    private static Path copyDefaultPackageFixture(Path folder) throws Exception {
        Path copy = folder.resolve("DefaultPackageFixture.class");
        try (InputStream in = StudentCodeTest.class.getResourceAsStream("/DefaultPackageFixture.class")) {
            Files.copy(in, copy);
        }
        return copy;
    }

    private static URLClassLoader loaderOf(Path folder) throws Exception {
        return new URLClassLoader(new URL[] {folder.toUri().toURL()}, ClassLoader.getPlatformClassLoader());
    }
}
