package io.github.valentinherrmann.levenshtein.fixtures;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/**
 * Student code that must neither earn a pass it did not deserve nor break the report of a failure
 * ({@code RobustnessTest}).
 */
public final class RobustnessFixtures {

    private RobustnessFixtures() {
    }

    /** Outcomes that must not count as the expected exception when a test expects a supertype. */
    public static class Critical {
        public Critical() { }
        public Critical(String text) { throw new SecurityException("forbidden by the sandbox"); }
        public Critical(int depth) { throw new StackOverflowError(); }
        public Critical(double size) { throw new IllegalArgumentException("own " + size); }

        public void forbidden() { throw new SecurityException("forbidden by the sandbox"); }
        public void failAssertion() { throw new AssertionError("checked by Ares"); }
        public void overflow() { throw new StackOverflowError(); }
        public void outOfMemory() { throw new OutOfMemoryError("too much"); }
        public void boom() { throw new IllegalStateException("boom"); }
        public void ownException() { throw new IllegalArgumentException("own"); }
    }

    /** Student code that passes on what a task threw in another thread, as {@code Future.get()} and {@code join()} do. */
    public static class Pooled {
        public Pooled() { }
        public Pooled(Throwable failure) throws ExecutionException { throw new ExecutionException(failure); }

        public void get(Throwable failure) throws ExecutionException { throw new ExecutionException(failure); }
        public void join(Throwable failure) { throw new CompletionException(failure); }
        public void rethrow(Throwable failure) throws Throwable { throw failure; }
        public int realPool() {
            return CompletableFuture.<Integer>supplyAsync(() -> { throw new IllegalStateException("boom"); }).join();
        }
    }

    /** Like {@link Pooled}, but abstract (instantiated through a generated subclass). */
    public abstract static class AbstractPooled {
        protected AbstractPooled(Throwable failure) throws ExecutionException { throw new ExecutionException(failure); }
    }

    /** A wrapper of the student whose cause can be set later, e.g. to form a circle. */
    public static class TaskFailed extends CompletionException {
        public TaskFailed() { }
    }

    /** A wrapper of the student that returns a new cause each time, so its causes never end. */
    public static class EndlessCause extends ExecutionException {
        @Override public synchronized Throwable getCause() { return new EndlessCause(); }
    }

    /** A wrapper of the student whose {@code getCause()} throws. */
    public static class BrokenCause extends ExecutionException {
        private final transient java.util.function.Supplier<RuntimeException> thrown;
        public BrokenCause(java.util.function.Supplier<RuntimeException> thrown) {
            super("own text");
            this.thrown = thrown;
        }
        @Override public synchronized Throwable getCause() { throw thrown.get(); }
    }

    /** Like {@link BrokenCause}, but what {@code getCause()} throws has such a {@code getCause()}, too. */
    public static class BrokenCauseAgain extends CompletionException {
        @Override public synchronized Throwable getCause() { throw new BrokenCauseAgain(); }
    }

    /** An exception that is no wrapper of another thread; its {@code getCause()} does something Ares forbids. */
    public static class ForbiddenCause extends RuntimeException {
        @Override public synchronized Throwable getCause() { throw new SecurityException("forbidden by the sandbox"); }
    }

    /** An error of a static initializer that is its own cause. */
    public static class EndlessInitializerError extends ExceptionInInitializerError {
        @Override public Throwable getCause() { return new ExecutionException(new EndlessInitializerError()); }
    }

    /** An object whose {@code toString()} does something Ares forbids in another thread. */
    public static class ForbiddenToStringInPool {
        @Override public String toString() { throw new CompletionException(new SecurityException("forbidden by the sandbox")); }
    }

    /** A text class of the student; its {@code toString()} is a stub, its {@code equals} compares identity. */
    public static class StubText implements CharSequence {
        @Override public int length() { return 0; }
        @Override public char charAt(int index) { return 0; }
        @Override public CharSequence subSequence(int start, int end) { return null; }
        @Override public String toString() { return "stub"; }
    }

    /** A text class of the student whose methods all fail. */
    public static class BrokenText implements CharSequence {
        @Override public int length() { throw new IllegalStateException("no length"); }
        @Override public char charAt(int index) { throw new IllegalStateException("no char"); }
        @Override public CharSequence subSequence(int start, int end) { throw new IllegalStateException("no part"); }
        @Override public String toString() { throw new IllegalStateException("no text"); }
    }

    /** A class of the student with the simple name of a JDK exception. */
    public static class IllegalArgumentException extends RuntimeException {
        public IllegalArgumentException(String message) { super(message); }
    }

    /** An object whose state every call changes. */
    public static class Counter {
        private int count;

        public Counter() { }
        public Counter(int start) { this.count = start; }

        public int increment() { return ++count; }
        public Counter self() { return this; }
    }

    /** An inner class (the student left out {@code static}) that changes its outer object. */
    public static class Outer {
        private int uses;

        public class Inner {
            public int use() { return ++uses; }
        }
    }

    /**
     * An attribute that is {@code static} although an instance attribute is expected, in a class whose static
     * initializer ends with an error of the virtual machine (thrown as it is, not as
     * {@link ExceptionInInitializerError}).
     */
    public static class OverflowingInit {
        private static int counter = overflow();

        private static int overflow() { throw new StackOverflowError(); }
    }

    /** A static attribute of a class that cannot be initialised; read by a test. */
    public static class BrokenRead {
        public static int value = 1;

        static {
            if (true) {
                throw new IllegalStateException("broken static");
            }
        }
    }

    /** A static attribute of a class that cannot be initialised; written by a test. */
    public static class BrokenWrite {
        public static int value = 1;

        static {
            if (true) {
                throw new IllegalStateException("broken static");
            }
        }
    }

    /** An exception whose {@code getMessage()} fails. */
    public static class BrokenMessage extends RuntimeException {
        @Override public String getMessage() { throw new IllegalStateException("no message"); }
    }

    /** An exception whose {@code getMessage()} does something Ares forbids. */
    public static class ForbiddenMessage extends RuntimeException {
        @Override public String getMessage() { throw new SecurityException("forbidden by the sandbox"); }
    }

    /** An object whose {@code toString()} fails. */
    public static class BrokenToString {
        @Override public String toString() { throw new IllegalStateException("no text"); }
    }

    /** An object whose {@code equals} fails. */
    public static class BrokenEquals {
        @Override public boolean equals(Object o) { throw new IllegalStateException("no equals"); }
        @Override public int hashCode() { return 1; }
    }

    /** An object whose {@code equals} does something Ares forbids. */
    public static class ForbiddenEquals {
        @Override public boolean equals(Object o) { throw new SecurityException("forbidden by the sandbox"); }
        @Override public int hashCode() { return 1; }
    }

    /** Methods whose exceptions and results are hard to show. */
    public static class Thrower {
        public void broken() { throw new BrokenMessage(); }
        public void forbiddenMessage() { throw new ForbiddenMessage(); }
        public void longMessage() { throw new IllegalStateException("x".repeat(5000)); }
        public Object weird() { return new BrokenToString(); }
    }

    /** A constructor that takes any object. */
    public static class TakesObject {
        public final Object value;

        public TakesObject(Object value) { this.value = value; }
    }
}
