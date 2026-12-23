package io.github.valentinherrmann.levenshtein;

/**
 * Connects the code that {@link StaticMockTransformer} puts into a student class with its {@link StaticMock}. Only
 * {@code public} because that code runs in the student's package; not part of the API.
 *
 * @hidden
 */
public final class StaticMockDispatch {

    private StaticMockDispatch() {
    }

    /**
     * Called at the start of every method of a class with a static mock.
     *
     * @param type the class that declares the method
     * @param key the method, see {@link MethodWrapper#signatureKey(java.lang.reflect.Method)}
     * @param self the object, or {@code null} for a static method
     * @param args the arguments
     * @return {@code null} to run the student's code; otherwise it is skipped, see {@link #exit}
     * @throws Throwable what the function of the override threw
     */
    public static Object[] enter(Class<?> type, String key, Object self, Object[] args) throws Throwable {
        return StaticMock.intercept(type, key, self, args);
    }

    /**
     * Called at the end of every method that {@link #enter} was called for.
     *
     * @param replaced the result of {@link #enter}
     * @param result the return value of the student's code, or the default value of the return type if it was skipped
     * @return the value to return
     */
    public static Object exit(Object[] replaced, Object result) {
        return replaced == null || replaced.length == 0 ? result : replaced[0];
    }
}
