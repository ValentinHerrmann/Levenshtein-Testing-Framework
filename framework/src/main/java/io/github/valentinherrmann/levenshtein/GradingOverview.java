package io.github.valentinherrmann.levenshtein;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;

/**
 * Developer tool: writes a Markdown table "Task, Test, Points" for the problem statement, so students see before the
 * exam which tests grade a task and how many points each of them gives. The texts follow
 * {@link LevenshteinSettings#getLanguage()}. Call it from a {@code main} method next to the tests, not from a test:
 * <pre>{@code
 * public static void main(String[] args) throws IOException {
 *     Files.writeString(Path.of("GradingOverview.md"), GradingOverview.markdown(
 *             GradingOverview.test("chooseProp", "testChooseProp[knownKeys]", 2),
 *             GradingOverview.test("chooseProp", "testChooseProp[unknownKeys]", 1),
 *             GradingOverview.test("Class Car", "Attributes[Car]", 1.5),
 *             GradingOverview.hiddenTests("chooseProp", 2)));
 * }
 * }</pre>
 *
 * <p>Nothing is read from the tests or from Artemis: the table shows exactly the rows given here. Students read it,
 * so list hidden tests with {@link #hiddenTests(String, double)}, which shows their points but takes no test
 * name.</p>
 */
public final class GradingOverview {

    private GradingOverview() {
    }

    /**
     * One row of the table, see {@link #test(String, String, double)} and {@link #hiddenTests(String, double)}.
     *
     * @param task the task as students know it
     * @param test the test name, or {@code null} for hidden tests, whose names are not shown
     * @param points the points
     */
    public record Row(String task, String test, double points) {
        /**
         * @throws IllegalArgumentException if a text is blank or the points are negative or not a finite number
         */
        public Row {
            if (task == null || task.isBlank() || (test != null && test.isBlank())) {
                throw new IllegalArgumentException("A row of the grading overview needs a task and a test name");
            }
            if (!Double.isFinite(points) || points < 0) {
                throw new IllegalArgumentException("Points must be a number of at least 0: " + points);
            }
        }
    }

    /**
     * @param task the task as students know it, e.g. {@code "chooseProp"}; Markdown is kept
     * @param test the test name as Artemis shows it, e.g. {@code "testChooseProp[knownKeys]"}
     * @param points the points of the test
     * @return a row for a test whose name students may see
     * @throws IllegalArgumentException if a text is blank or the points are negative or not a finite number
     */
    public static Row test(String task, String test, double points) {
        return new Row(task, test == null ? "" : test, points);
    }

    /**
     * @param task the task as students know it, e.g. {@code "chooseProp"}; Markdown is kept
     * @param points the points of all hidden tests of the task together
     * @return a row that shows "hidden tests" instead of their names
     * @throws IllegalArgumentException if the task is blank or the points are negative or not a finite number
     */
    public static Row hiddenTests(String task, double points) {
        return new Row(task, null, points);
    }

    /**
     * Creates the table: one line per row in the given order, a line with the sum of all points, and a sentence that
     * every test, so also a structural test for its whole group of elements, gives all of its points or none.
     *
     * @param rows the rows, normally sorted by task
     * @return the Markdown text, ending with a line break
     * @throws IllegalArgumentException if there are no rows or a test is listed twice
     */
    public static String markdown(Row... rows) {
        if (rows.length == 0) {
            throw new IllegalArgumentException("The grading overview has no rows");
        }
        StringBuilder out = new StringBuilder(Messages.GRADING_OVERVIEW_HEADER.get()).append("\n|---|---|---:|\n");
        BigDecimal total = BigDecimal.ZERO;
        Set<String> tests = new HashSet<>();
        for (Row row : rows) {
            if (row.test() != null && !tests.add(row.test())) {
                throw new IllegalArgumentException("Test listed twice: " + row.test());
            }
            BigDecimal points = BigDecimal.valueOf(row.points());
            total = total.add(points);
            String test = row.test() == null ? Messages.GRADING_OVERVIEW_HIDDEN_TESTS.get() : "`" + cell(row.test()) + "`";
            out.append("| ").append(cell(row.task())).append(" | ").append(test).append(" | ")
                    .append(number(points)).append(" |\n");
        }
        return out.append("| **").append(Messages.GRADING_OVERVIEW_TOTAL.get()).append("** | | **")
                .append(number(total)).append("** |\n\n")
                .append(Messages.GRADING_OVERVIEW_ALL_OR_NOTHING.get()).append('\n').toString();
    }

    /** A table cell is one line, and a pipe (also inside backticks) would end it. */
    private static String cell(String text) {
        return text.strip().replaceAll("\\R", " ").replace("|", "\\|");
    }

    private static String number(BigDecimal points) {
        return points.stripTrailingZeros().toPlainString();
    }
}
