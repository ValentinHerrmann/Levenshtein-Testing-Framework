package io.github.valentinherrmann.levenshtein;

import static io.github.valentinherrmann.levenshtein.GradingOverview.hiddenTests;
import static io.github.valentinherrmann.levenshtein.GradingOverview.markdown;
import static io.github.valentinherrmann.levenshtein.GradingOverview.test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link GradingOverview}, the Markdown table for the problem statement.
 */
class GradingOverviewTest {

    @AfterEach
    void resetSettings() {
        LevenshteinSettings.reset();
    }

    @Test
    void tableShowsTasksTestsPointsAndTheSum() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        assertThat(markdown(
                test("chooseProp", "testChooseProp[knownKeys]", 2),
                hiddenTests("chooseProp", 10),
                test("Class Car", "Attributes[Car]", 0.1),
                test("Class Car", "Methods[Car]", 0.2),
                test("Class Car", "Class[Car]", 0)))
                .isEqualTo("""
                        | Task | Test | Points |
                        |---|---|---:|
                        | chooseProp | `testChooseProp[knownKeys]` | 2 |
                        | chooseProp | hidden tests | 10 |
                        | Class Car | `Attributes[Car]` | 0.1 |
                        | Class Car | `Methods[Car]` | 0.2 |
                        | Class Car | `Class[Car]` | 0 |
                        | **Total** | | **12.3** |

                        Every test gives all of its points or none. A structural test checks a whole group of \
                        elements: if one of them is missing or deviates, the whole group gives no points.
                        """);
    }

    @Test
    void tableIsGermanByDefault() {
        assertThat(markdown(test("Aufgabe 1", "testA", 1), hiddenTests("Aufgabe 1", 1.5)))
                .isEqualTo("""
                        | Aufgabe | Test | Punkte |
                        |---|---|---:|
                        | Aufgabe 1 | `testA` | 1 |
                        | Aufgabe 1 | versteckte Tests | 1.5 |
                        | **Summe** | | **2.5** |

                        Jeder Test gibt alle seine Punkte oder keine. Ein Struktur-Test prüft eine ganze Gruppe \
                        von Elementen: Fehlt eines oder weicht es ab, gibt die ganze Gruppe keine Punkte.
                        """);
    }

    @Test
    void textsStayInsideTheirCell() {
        assertThat(markdown(test(" a | b\nc\r\nd ", "testOr[a|b]", 1)))
                .contains("\n| a \\| b c d | `testOr[a\\|b]` | 1 |\n");
    }

    @Test
    void wrongRowsAreRejected() {
        for (String blank : new String[] {null, "", " "}) {
            assertThatThrownBy(() -> test(blank, "testA", 1)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("A row of the grading overview needs a task and a test name");
            assertThatThrownBy(() -> test("T", blank, 1)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("A row of the grading overview needs a task and a test name");
            assertThatThrownBy(() -> hiddenTests(blank, 1)).isInstanceOf(IllegalArgumentException.class);
        }
        for (double wrong : new double[] {-0.5, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThatThrownBy(() -> test("T", "testA", wrong)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Points must be a number of at least 0: " + wrong);
        }
    }

    @Test
    void tableNeedsRowsAndEveryTestOnce() {
        assertThatThrownBy(() -> markdown()).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The grading overview has no rows");
        assertThatThrownBy(() -> markdown(test("A", "testA", 1), test("B", "testA", 1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Test listed twice: testA");
        assertThat(markdown(hiddenTests("A", 1), hiddenTests("A", 1))).contains("**2**");
    }
}
