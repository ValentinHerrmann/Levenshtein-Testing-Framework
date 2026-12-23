package io.github.valentinherrmann.example.tests;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.tum.cit.ase.ares.api.Policy;
import de.tum.cit.ase.ares.api.StrictTimeout;
import io.github.valentinherrmann.example.vehicles.SandboxControl;
import io.github.valentinherrmann.levenshtein.ClassWrapper;
import io.github.valentinherrmann.levenshtein.LevenshteinTest;
import io.github.valentinherrmann.levenshtein.MethodWrapper;
import io.github.valentinherrmann.levenshtein.StaticMock;

import java.util.List;
import java.util.concurrent.ForkJoinPool;

import org.junit.jupiter.api.Test;
import org.junit.platform.commons.support.AnnotationSupport;

/**
 * Regression guard for the sandbox itself: if Ares 2 is not active (missing weaving, missing test-type
 * annotation, wrong {@code withinPath}, ...), these tests fail instead of every other test silently running
 * unsupervised. See {@link TimeoutControlTest} for the deadline.
 */
@LevenshteinTest
@Policy(value = "test/SecurityPolicy.yaml", withinPath = "classes/io/github/valentinherrmann/example/vehicles")
public class SecurityControlTest {

    /** Positive control: what the policy permits must keep working. */
    @Test
    void permittedFileIsReadable() throws Exception {
        assertThat(SandboxControl.readPermittedFile()).isEqualTo("allowed");
    }

    /** Negative control: everything else in the same domain must be rejected. */
    @Test
    void testConfigurationIsNotReadableByStudentCode() {
        // assert on the file name, not the (localized) message text
        assertThatThrownBy(SandboxControl::readTestConfiguration)
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("SecurityPolicy.yaml");
    }

    /**
     * The framework shows the message of Ares, also if the student code wraps the exception or the operation runs in a
     * static initialiser. The JVM throws another exception for each later use of such a class.
     */
    @Test
    void messageOfAresIsShownWhateverWrapsIt() {
        String pkg = "io.github.valentinherrmann.example.vehicles";
        ClassWrapper<Object> control = ClassWrapper.reference("SandboxControl", pkg);
        ClassWrapper<Object> configuration = ClassWrapper.reference("SandboxControl$Configuration", pkg);
        for (MethodWrapper<Object, ?> method : List.of(
                new MethodWrapper<>(control, "readTestConfigurationUnchecked", String.class, "public", "static"),
                new MethodWrapper<>(configuration, "length", int.class, "public", "static"),
                new MethodWrapper<>(configuration, "length", int.class, "public", "static"))) {
            assertThatThrownBy(() -> method.invokeExpectingException(RuntimeException.class, null))
                    .isExactlyInstanceOf(SecurityException.class)
                    .hasMessageContaining("SecurityPolicy.yaml");
        }
    }

    /** Static mocks must work in this setup, and the sandbox must stay active with them and after them. */
    @Test
    void staticMocksWorkInTheSandbox() throws Exception {
        ClassWrapper<Object> control =
                ClassWrapper.reference("SandboxControl", "io.github.valentinherrmann.example.vehicles");
        MethodWrapper<Object, String> readPermittedFile =
                new MethodWrapper<>(control, "readPermittedFile", String.class, "public", "static");
        try (StaticMock<Object> mock = control.mockStatic().returning(readPermittedFile, "mocked")) {
            assertThat(SandboxControl.readPermittedFile()).isEqualTo("mocked");
            mock.assertCalled(readPermittedFile, 1);
            testConfigurationIsNotReadableByStudentCode();
        }
        permittedFileIsReadable();
        testConfigurationIsNotReadableByStudentCode();
    }

    /** Tasks in the common pool must run in parallel on every machine, see the option in the build file. */
    @Test
    void commonPoolHasTwoThreads() {
        assertThat(ForkJoinPool.getCommonPoolParallelism()).isEqualTo(2);
    }

    /** The composed annotation must carry the Ares test type and a default deadline. */
    @Test
    void levenshteinTestComposesAresAnnotations() {
        assertThat(AnnotationSupport.findAnnotation(SecurityControlTest.class, de.tum.cit.ase.ares.api.jupiter.Public.class))
                .isPresent();
        assertThat(AnnotationSupport.findAnnotation(SecurityControlTest.class, StrictTimeout.class))
                .hasValueSatisfying(timeout -> assertThat(timeout.value()).isEqualTo(5));
    }
}
