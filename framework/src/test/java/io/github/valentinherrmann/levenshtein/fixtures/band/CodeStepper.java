package io.github.valentinherrmann.levenshtein.fixtures.band;

import io.github.valentinherrmann.levenshtein.fixtures.CodeFixtures;

/** For the code checks: declares methods named like package-private ones of its superclass, without overriding them. */
public class CodeStepper extends CodeFixtures.Steps {
    private void privateStep(int n) {
        while (n > 0) {
            n--;
        }
    }

    static void staticStep(int n) {
        while (n > 0) {
            n--;
        }
    }
}
