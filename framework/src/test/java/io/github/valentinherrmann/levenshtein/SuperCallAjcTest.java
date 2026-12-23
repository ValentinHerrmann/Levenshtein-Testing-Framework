package io.github.valentinherrmann.levenshtein;

/**
 * All tests of {@link SuperCallTest} on class files of {@code ajc}.
 */
class SuperCallAjcTest extends SuperCallTest {
    @Override
    ClassLoader fixtures() {
        return CompiledFixtures.AJC;
    }
}
