package io.github.valentinherrmann.example.tests;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.tum.cit.ase.ares.api.Policy;
import io.github.valentinherrmann.levenshtein.ClassWrapper;
import io.github.valentinherrmann.levenshtein.LevenshteinTest;
import io.github.valentinherrmann.levenshtein.MethodWrapper;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Regression guard for the checks of loops, streams and recursion ({@code assertNoLoops}, ...): they read the class
 * files of the student code, which Ares 2 changes during the build. See {@link SecurityControlTest} for the sandbox.
 */
@LevenshteinTest
@Policy(value = "test/SecurityPolicy.yaml", withinPath = "classes/io/github/valentinherrmann/example/vehicles")
public class CodeCheckControlTest {

    private static final ControlWrapper control = new ControlWrapper();

    @Test
    void sumIsRecursiveWithoutLoopsAndStreams() {
        control.sum.assertRecursive();
        control.sum.assertNoLoops();
        control.sum.assertNoStreams();
        // these checks look only at how the code is written: always test the result as well
        assertThat(control.sum.invoke(4)).isEqualTo(10);
    }

    @Test
    void loopIsFoundInWovenCode() {
        assertThatThrownBy(control.readAll::assertNoLoops).isInstanceOf(AssertionError.class)
                .hasMessageContaining("Schleife in CodeCheckControl.readAll(int), Zeile 26");
        assertThatThrownBy(control::assertNoLoops).isInstanceOf(AssertionError.class)
                .hasMessageContaining("Klasse:")
                .hasMessageEndingWith("Tatsächlich: Schleife in CodeCheckControl.readAll(int), Zeile 26");
        assertThatThrownBy(control.readAll::assertRecursive).isInstanceOf(AssertionError.class)
                .hasMessageContaining("kein rekursiver Aufruf gefunden");
        assertThat(control.readAll.invoke(2)).isEqualTo(2 * "allowed".length());
    }

    @Test
    void guardedSwitchIsNoLoopInWovenCode() {
        control.classify.assertNoLoops();
        assertThat(control.classify.invoke("")).isEqualTo("allowed".length());
    }

    @Test
    void streamIsFound() {
        control.evenCount.assertUsesStreams();
        assertThatThrownBy(control.evenCount::assertNoStreams).isInstanceOf(AssertionError.class)
                .hasMessageContaining("Stream in CodeCheckControl.evenCount(List), Zeile 43: List.stream()");
        assertThatThrownBy(control::assertNoStreams).isInstanceOf(AssertionError.class);
        assertThatThrownBy(control.readAll::assertUsesStreams).isInstanceOf(AssertionError.class)
                .hasMessageContaining("kein Stream gefunden");
        assertThat(control.evenCount.invoke(List.of(1, 2, 4))).isEqualTo(2L);
    }

    private static final class ControlWrapper extends ClassWrapper<Object> {

        private final MethodWrapper<Object, Integer> sum =
                new MethodWrapper<>(this, "sum", int.class, new Class<?>[] {int.class}, "public", "static");
        private final MethodWrapper<Object, Integer> readAll =
                new MethodWrapper<>(this, "readAll", int.class, new Class<?>[] {int.class}, "public", "static");
        private final MethodWrapper<Object, Integer> classify =
                new MethodWrapper<>(this, "classify", int.class, new Class<?>[] {Object.class}, "public", "static");
        private final MethodWrapper<Object, Long> evenCount =
                new MethodWrapper<>(this, "evenCount", long.class, new Class<?>[] {List.class}, "public", "static");

        private ControlWrapper() {
            super("CodeCheckControl", "io.github.valentinherrmann.example.vehicles", "public", "final");
        }

        @Override
        public Object getObj(boolean forceNew) {
            return null; // only static methods
        }
    }
}
