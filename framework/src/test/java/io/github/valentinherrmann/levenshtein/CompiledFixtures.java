package io.github.valentinherrmann.levenshtein;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.aspectj.bridge.IMessage;
import org.aspectj.bridge.MessageHandler;
import org.aspectj.bridge.Version;
import org.aspectj.lang.JoinPoint;
import org.aspectj.tools.ajc.Main;

/**
 * Fixtures compiled with {@code ajc}, the compiler of the Maven template, whose class files differ from those of
 * {@code javac}. The class files are kept in {@code target}, in a folder named after the content of the sources and
 * the version of {@code ajc}: PIT starts dozens of JVMs, and compiling them again in each one would make it much
 * slower.
 */
final class CompiledFixtures {

    private static final List<String> OPTIONS = List.of("-25", "-g", "-proc:none", "-nowarn");
    private static final Path SOURCES = Path.of("src/test/java/io/github/valentinherrmann/levenshtein/fixtures");

    static final ClassLoader AJC = load("CodeFixtures.java", "band/CodeStepper.java", "SuperFixtures.java");

    private CompiledFixtures() {
    }

    private static ClassLoader load(String... files) {
        try {
            // ajc fails with an empty class path; the fixtures use only the JDK
            Path runtime = Path.of(JoinPoint.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path target = Files.createDirectories(Path.of("target"));
            Path compiled = target.resolve("ajc-fixtures-" + key(files));
            if (!Files.isDirectory(compiled)) {
                Path out = Files.createTempDirectory(target, "ajc-fixtures-new");
                compile(runtime, out, files);
                try {
                    Files.move(out, compiled, StandardCopyOption.ATOMIC_MOVE);
                }
                catch (FileSystemException e) {
                    if (!Files.isDirectory(compiled)) {
                        throw e;
                    }
                    // another JVM of PIT was faster and compiled the same files
                }
            }
            return new URLClassLoader(new URL[] {compiled.toUri().toURL()}, ClassLoader.getPlatformClassLoader());
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        catch (URISyntaxException | NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Differs as soon as other class files are to be expected. */
    private static String key(String... files) throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update((Version.getText() + " " + Runtime.version() + " " + OPTIONS).getBytes());
        for (String file : files) {
            digest.update(Files.readAllBytes(SOURCES.resolve(file)));
        }
        return new BigInteger(1, digest.digest()).toString(16);
    }

    private static void compile(Path runtime, Path out, String... files) {
        List<String> args = new ArrayList<>(OPTIONS);
        args.addAll(List.of("-classpath", runtime.toString(), "-d", out.toString()));
        for (String file : files) {
            args.add(SOURCES.resolve(file).toString());
        }
        MessageHandler messages = new MessageHandler();
        new Main().run(args.toArray(String[]::new), messages);
        if (messages.hasAnyMessage(IMessage.ERROR, true)) {
            throw new IllegalStateException(Arrays.toString(messages.getMessages(IMessage.ERROR, true)));
        }
    }
}
