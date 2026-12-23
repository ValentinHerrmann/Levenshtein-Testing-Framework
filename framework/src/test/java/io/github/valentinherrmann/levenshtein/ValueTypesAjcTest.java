package io.github.valentinherrmann.levenshtein;

/**
 * All tests of {@link ValueTypesTest} on class files of {@code ajc}.
 */
class ValueTypesAjcTest extends ValueTypesTest {
    @Override
    ClassLoader fixtures() {
        return CompiledFixtures.AJC;
    }
}
