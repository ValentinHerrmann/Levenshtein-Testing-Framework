package io.github.valentinherrmann.levenshtein;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.security.ProtectionDomain;
import java.util.function.Supplier;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.agent.ByteBuddyAgent;
import net.bytebuddy.asm.Advice;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.implementation.bytecode.assign.Assigner;
import net.bytebuddy.matcher.ElementMatcher;

import static net.bytebuddy.matcher.ElementMatchers.isMethod;
import static net.bytebuddy.matcher.ElementMatchers.isSynthetic;
import static net.bytebuddy.matcher.ElementMatchers.nameStartsWith;
import static net.bytebuddy.matcher.ElementMatchers.named;
import static net.bytebuddy.matcher.ElementMatchers.not;
import static net.bytebuddy.matcher.ElementMatchers.takesArguments;

/**
 * Lets every method of one loaded class ask {@link StaticMockDispatch} first, by retransforming the class with Byte
 * Buddy {@link Advice}. The JVM passes the class file as other agents left it (e.g. PIT), so their changes stay.
 */
final class StaticMockTransformer implements ClassFileTransformer {

    /** Its code is copied into the student's methods, so keep every decision in {@link StaticMockDispatch}. */
    static final class Interception {
        @Advice.OnMethodEnter(skipOn = Advice.OnNonDefaultValue.class)
        static Object[] enter(@Advice.Origin Class<?> type, @Advice.Origin("#m#s") String key,
                              @Advice.This(optional = true) Object self, @Advice.AllArguments Object[] args) throws Throwable {
            return StaticMockDispatch.enter(type, key, self, args);
        }

        @Advice.OnMethodExit
        static void exit(@Advice.Enter Object[] replaced,
                         @Advice.Return(readOnly = false, typing = Assigner.Typing.DYNAMIC) Object result) {
            result = StaticMockDispatch.exit(replaced, result);
        }
    }

    private final Class<?> mocked;
    private final Instrumentation instrumentation;
    /** The JVM ignores what a transformer throws, so it is kept here. */
    private Throwable failure;

    private StaticMockTransformer(Class<?> mocked, Instrumentation instrumentation) {
        this.mocked = mocked;
        this.instrumentation = instrumentation;
    }

    /** No lambda bodies, no methods that AspectJ added and none that the compiler added to an enum. */
    private ElementMatcher<MethodDescription> intercepted() {
        ElementMatcher.Junction<MethodDescription> matcher =
                isMethod().and(not(isSynthetic())).and(not(nameStartsWith("ajc$")));
        if (mocked.isEnum()) {
            matcher = matcher.and(not(named("values").and(takesArguments(0))
                    .or(named("valueOf").and(takesArguments(String.class)))));
        }
        return matcher;
    }

    /** Whether the method is {@code values()} or {@code valueOf(String)} of an enum. */
    static boolean isGeneratedEnumMethod(Method method) {
        Class<?>[] parameters = method.getParameterTypes();
        // an enum cannot declare these signatures itself
        return method.getDeclaringClass().isEnum() && (method.getName().equals("values") && parameters.length == 0
                || method.getName().equals("valueOf") && parameters.length == 1 && parameters[0] == String.class);
    }

    static StaticMockTransformer install(Class<?> mocked, Instrumentation instrumentation) {
        StaticMockTransformer transformer = new StaticMockTransformer(mocked, instrumentation);
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(mocked);
        }
        catch (Exception | LinkageError e) {
            transformer.failure = e;
        }
        if (transformer.failure != null) {
            instrumentation.removeTransformer(transformer);
            throw new IllegalStateException("mockStatic() cannot change " + mocked, transformer.failure);
        }
        return transformer;
    }

    /** Gives the class its own code back. */
    void uninstall() {
        instrumentation.removeTransformer(this);
        try {
            instrumentation.retransformClasses(mocked);
        }
        catch (Exception | LinkageError e) {
            throw new IllegalStateException("mockStatic() cannot restore " + mocked, e);
        }
    }

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] classFile) {
        if (redefined != mocked) {
            return null; // another class: unchanged
        }
        try {
            return new ByteBuddy()
                    .decorate(mocked, ClassFileLocator.Simple.of(mocked.getName(), classFile))
                    .visit(Advice.to(Interception.class)
                            .on(intercepted()))
                    .make().getBytes();
        }
        catch (Throwable t) {
            failure = t;
            return null;
        }
    }

    static Instrumentation instrumentation() {
        return instrumentation(() -> ByteBuddyAgent.install()); // no method reference: the class may be missing
    }

    static Instrumentation instrumentation(Supplier<Instrumentation> agent) {
        try {
            return agent.get();
        }
        catch (RuntimeException | LinkageError e) {
            throw new IllegalStateException("mockStatic() needs the Byte Buddy agent. Start the test JVM with"
                    + " -javaagent:<path of byte-buddy-agent.jar>, see"
                    + " https://levenshtein.valentin-herrmann.com/ares-setup/#agent-for-static-mocks", e);
        }
    }
}
