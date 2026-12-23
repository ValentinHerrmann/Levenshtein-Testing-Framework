package io.github.valentinherrmann.levenshtein;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.aspectj.bridge.IMessage;
import org.aspectj.bridge.MessageHandler;
import org.aspectj.lang.JoinPoint;
import org.aspectj.tools.ajc.Main;

/**
 * Fixtures compiled with {@code ajc}, the compiler of the Maven template, whose class files differ from those of
 * {@code javac}. They are compiled once per JVM, into a folder of its own because PIT runs several JVMs at once.
 */
final class CompiledFixtures {

    static final ClassLoader AJC = compile("CodeFixtures.java", "band/CodeStepper.java", "SuperFixtures.java");

    private CompiledFixtures() {
    }

    private static ClassLoader compile(String... files) {
        try {
            Path out = Files.createTempDirectory(Files.createDirectories(Path.of("target")), "ajc-fixtures");
            Path sources = Path.of("src/test/java/io/github/valentinherrmann/levenshtein/fixtures");
            // ajc fails with an empty class path; the fixtures use only the JDK
            URL runtime = JoinPoint.class.getProtectionDomain().getCodeSource().getLocation();
            List<String> args = new ArrayList<>(List.of("-25", "-g", "-proc:none", "-nowarn",
                    "-classpath", Path.of(runtime.toURI()).toString(), "-d", out.toString()));
            for (String file : files) {
                args.add(sources.resolve(file).toString());
            }
            MessageHandler messages = new MessageHandler();
            new Main().run(args.toArray(String[]::new), messages);
            if (messages.hasAnyMessage(IMessage.ERROR, true)) {
                throw new IllegalStateException(Arrays.toString(messages.getMessages(IMessage.ERROR, true)));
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
}
