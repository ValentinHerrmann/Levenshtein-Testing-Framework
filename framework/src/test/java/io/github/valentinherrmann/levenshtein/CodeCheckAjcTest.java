package io.github.valentinherrmann.levenshtein;

/**
 * All tests of {@link CodeCheckTest} on class files of {@code ajc}.
 */
class CodeCheckAjcTest extends CodeCheckTest {
    @Override
    ClassLoader fixtures() {
        return CompiledFixtures.AJC;
    }
}
