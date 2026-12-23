package io.github.valentinherrmann.levenshtein.fixtures;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

/** Getters and setters of arrays (#76): {@link Correct} ones, and {@link Wrong} ones that change an array in place. */
@SuppressWarnings("unused")
public final class ArrayFixtures {

    private ArrayFixtures() {
    }

    /** Every pair is correct. Setters with a condition reject an array that starts with a negative number. */
    public static class Correct {
        private int[] stored = {};
        private int[] cloned = {};
        private int[] ownArray = {};
        private int[] kept = {};
        private int[] thrown = {};
        private int[] restored = {};
        private int[][] grid = {};
        private int[][] deepGrid = {};
        private StringBuilder[] lines = {};
        private Object[] nested = {};
        private Integer[] boxed = {};
        private Integer[] mixed = {};

        public int[] getStored() {
            return stored;
        }

        public void setStored(int[] stored) {
            this.stored = stored;
        }

        public int[] getCloned() {
            return cloned.clone();
        }

        /** The array of the caller changes, but the stored content is right. */
        public void setCloned(int[] cloned) {
            this.cloned = cloned.clone();
            Arrays.fill(cloned, 0);
        }

        public int[] getOwnArray() {
            return Arrays.copyOf(ownArray, ownArray.length);
        }

        /** Copies into the old array if it has the right size. */
        public void setOwnArray(int[] ownArray) {
            if (this.ownArray.length != ownArray.length) {
                this.ownArray = new int[ownArray.length];
            }
            for (int i = 0; i < ownArray.length; i++) {
                this.ownArray[i] = ownArray[i];
            }
        }

        public int[] getKept() {
            return kept;
        }

        public void setKept(int[] kept) {
            if (kept[0] >= 0) {
                this.kept = kept;
            }
        }

        public int[] getThrown() {
            return thrown.clone();
        }

        public void setThrown(int[] thrown) {
            if (thrown[0] < 0) {
                throw new IllegalArgumentException("negative");
            }
            this.thrown = thrown.clone();
        }

        public int[] getRestored() {
            return restored;
        }

        /** Writes into the old array and goes back to a copy of it if the new value is invalid. */
        public void setRestored(int[] restored) {
            int[] old = this.restored.clone();
            if (this.restored.length != restored.length) {
                this.restored = new int[restored.length];
            }
            System.arraycopy(restored, 0, this.restored, 0, restored.length);
            if (restored[0] < 0) {
                this.restored = old;
            }
        }

        public int[][] getGrid() {
            return grid;
        }

        public void setGrid(int[][] grid) {
            this.grid = grid;
        }

        public int[][] getDeepGrid() {
            return Arrays.stream(deepGrid).map(int[]::clone).toArray(int[][]::new);
        }

        public void setDeepGrid(int[][] deepGrid) {
            this.deepGrid = Arrays.stream(deepGrid).map(int[]::clone).toArray(int[][]::new);
        }

        public StringBuilder[] getLines() {
            return lines;
        }

        public void setLines(StringBuilder[] lines) {
            this.lines = lines.clone();
        }

        public Object[] getNested() {
            return nested;
        }

        public void setNested(Object[] nested) {
            this.nested = nested;
        }

        public Integer[] getBoxed() {
            return boxed;
        }

        public void setBoxed(Integer[] boxed) {
            this.boxed = boxed;
        }

        public int[] getMixed() {
            return Arrays.stream(mixed).mapToInt(i -> i).toArray();
        }

        public void setMixed(int[] mixed) {
            this.mixed = Arrays.stream(mixed).boxed().toArray(Integer[]::new);
        }
    }

    /** Every pair changes elements in place. */
    public static class Wrong {
        private int[] sortedAfter = {};

        /** The returned copy is right, but the attribute is sorted. */
        public int[] getSortedAfter() {
            int[] copy = sortedAfter.clone();
            Arrays.sort(sortedAfter);
            return copy;
        }

        public void setSortedAfter(int[] sortedAfter) {
            this.sortedAfter = sortedAfter;
        }

        private int[] raised = {};
        private int[] raisedCopy = {};
        private int[] cleared = {};
        private int[] sorted = {};
        private int[] drained = {};
        private final int[] counter = {1, 2};
        private int[][] grid = {};
        private StringBuilder[] lines = {};
        private Object[] notes = {};
        private Integer[] boxed = {};
        private Integer[] mixed = {};
        private double[] ratios = {0};
        private List<Integer> list = new ArrayList<>();

        public int[] getRaised() {
            return raised;
        }

        public void setRaised(int[] raised) {
            raised[0]++;
            this.raised = raised;
        }

        public int[] getRaisedCopy() {
            return raisedCopy.clone();
        }

        public void setRaisedCopy(int[] raisedCopy) {
            raisedCopy[0]++;
            this.raisedCopy = raisedCopy.clone();
        }

        public int[] getCleared() {
            return cleared;
        }

        /** Should reject an array that starts with a negative number, but clears the old one. */
        public void setCleared(int[] cleared) {
            if (cleared[0] < 0) {
                Arrays.fill(this.cleared, 0);
            }
            else {
                this.cleared = cleared;
            }
        }

        public int[] getSorted() {
            Arrays.sort(sorted);
            return sorted;
        }

        public void setSorted(int[] sorted) {
            this.sorted = sorted;
        }

        /** Returns the right content, but changes the attribute afterwards. */
        public int[] getDrained() {
            int[] result = drained.clone();
            Arrays.fill(drained, 0);
            return result;
        }

        public void setDrained(int[] drained) {
            this.drained = drained;
        }

        public int[] getCounter() {
            counter[0]++;
            return counter;
        }

        public int[][] getGrid() {
            return grid;
        }

        public void setGrid(int[][] grid) {
            grid[1][0]++;
            this.grid = grid;
        }

        public StringBuilder[] getLines() {
            return lines;
        }

        public void setLines(StringBuilder[] lines) {
            lines[0].append('!');
            this.lines = lines;
        }

        public Object[] getNotes() {
            return notes;
        }

        public void setNotes(Object[] notes) {
            ((StringBuffer) notes[0]).append('!');
            this.notes = notes;
        }

        public Integer[] getBoxed() {
            return boxed;
        }

        public void setBoxed(Integer[] boxed) {
            boxed[0]++;
            this.boxed = boxed;
        }

        public int[] getMixed() {
            return Arrays.stream(mixed).mapToInt(i -> i).toArray();
        }

        public void setMixed(int[] mixed) {
            mixed[0]++;
            this.mixed = Arrays.stream(mixed).boxed().toArray(Integer[]::new);
        }

        public double[] getRatios() {
            return ratios;
        }

        /** Always writes into the same array. */
        public void setRatios(double[] ratios) {
            this.ratios[0] = ratios[0] + 0.0001;
        }

        public List<Integer> getList() {
            return list;
        }

        public void setList(List<Integer> list) {
            list.set(0, 0);
            this.list = list;
        }
    }
}
