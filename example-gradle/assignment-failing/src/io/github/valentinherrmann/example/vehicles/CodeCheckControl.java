package io.github.valentinherrmann.example.vehicles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * EXAMPLE ONLY - not part of an exercise. Stands in for student code with loops, streams, recursion and super(...), so
 * that {@code CodeCheckControlTest} can prove that the checks of the framework read the class files of this build
 * correctly. The methods and the constructor that read a file contain code woven in by Ares 2.
 */
public final class CodeCheckControl {

    private CodeCheckControl() {
    }

    /** Recursive, without a loop. */
    public static int sum(int n) {
        return n <= 0 ? 0 : n + sum(n - 1);
    }

    /** A loop around a woven call. */
    public static int readAll(int times) throws IOException {
        int length = 0;
        for (int i = 0; i < times; i++) {
            length += Files.readString(Path.of("test/sandbox/allowed.txt")).trim().length();
        }
        return length;
    }

    /** No loop, although a switch with guards is compiled to a jump back. */
    public static int classify(Object value) throws IOException {
        return switch (value) {
            case Integer i when i > 5 -> 1;
            case String s when s.isEmpty() -> Files.readString(Path.of("test/sandbox/allowed.txt")).trim().length();
            default -> 0;
        };
    }

    /** A stream. */
    public static long evenCount(List<Integer> numbers) {
        return numbers.stream().filter(n -> n % 2 == 0).count();
    }

    static class Text {

        private final String path;
        private final String content;

        Text(String path, String content) {
            this.path = path;
            this.content = content;
        }
    }

    /** Passes the path and the content of the file to the superclass. */
    static class Note extends Text {

        Note(String path, int pages) throws IOException {
            super(path, Files.readString(Path.of(path)));
        }
    }
}
