package io.github.valentinherrmann.levenshtein;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * The fixtures of {@link CompiledFixtures} as compiled by {@code javac}, copied into a folder of their own: a code
 * check reads every class file in the folder of a class, and there are three times as many with all test classes.
 */
final class JavacFixtures {

    static final ClassLoader LOADER = copy();

    private JavacFixtures() {
    }

    private static ClassLoader copy() {
        try {
            Path classes = Path.of(JavacFixtures.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path out = Files.createTempDirectory(Files.createDirectories(Path.of("target")), "javac-fixtures");
            try (Stream<Path> files = Files.walk(classes.resolve("io/github/valentinherrmann/levenshtein/fixtures"))) {
                for (Path file : files.filter(JavacFixtures::isCopied).toList()) {
                    Path copy = out.resolve(classes.relativize(file));
                    Files.createDirectories(copy.getParent());
                    Files.copy(file, copy);
                }
            }
            return new URLClassLoader(new URL[] {out.toUri().toURL()}, ClassLoader.getPlatformClassLoader());
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The classes of CodeFixtures.java, CodeStepper.java and SuperFixtures.java. */
    private static boolean isCopied(Path file) {
        return file.getFileName().toString().matches("(Code|SuperFixtures).*\\.class");
    }
}
