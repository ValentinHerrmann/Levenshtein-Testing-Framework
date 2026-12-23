package io.github.valentinherrmann.levenshtein;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.MethodModel;
import java.lang.constant.ClassDesc;
import java.lang.invoke.MethodType;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * The class files of the student's code: every class file below the class path folder of one class (Maven:
 * {@code target/classes}, Gradle: {@code build/classes/java/main}). Test classes and libraries are in other folders
 * or JARs, so they do not belong to it. Only files are read: no class is loaded or initialized.
 *
 * <p>Classes are identified by their internal name, e.g. {@code band/Drummer$Stick}.</p>
 */
final class StudentCode {

    private final Map<String, ClassModel> classes = new TreeMap<>();

    private StudentCode() {
    }

    /**
     * @param c a class of the student
     * @return all class files in the class path folder of this class
     * @throws IllegalStateException if the class is not in a folder (e.g. in a JAR) or a class file is not readable
     */
    static StudentCode of(Class<?> c) {
        String name = internalName(c);
        URL url = c.getResource("/" + name + ".class");
        if (url == null || !"file".equals(url.getProtocol())) {
            throw new IllegalStateException("The class file of " + c.getName()
                    + " is not in a class path folder; only compiled student code can be checked");
        }
        StudentCode code = new StudentCode();
        try {
            Path folder = Path.of(url.toURI());
            for (int i = 0; i < name.split("/").length; i++) {
                folder = folder.getParent();
            }
            code.readFolder(folder);
        }
        catch (IOException | URISyntaxException e) {
            throw new IllegalStateException("The class files next to " + url + " cannot be read", e);
        }
        return code;
    }

    private void readFolder(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".class")).toList()) {
                ClassModel model = parse(file);
                classes.put(model.thisClass().asInternalName(), model);
            }
        }
    }

    private static ClassModel parse(Path file) throws IOException {
        try {
            return ClassFile.of().parse(Files.readAllBytes(file));
        }
        catch (IllegalArgumentException e) {
            throw new IllegalStateException("The class file " + file + " is broken", e);
        }
    }

    /**
     * @param c a class of the student
     * @return its class file, or {@code null} if it is no student class
     */
    ClassModel model(Class<?> c) {
        return model(internalName(c));
    }

    /**
     * @param internalName the internal name of a class
     * @return its class file, or {@code null} if it is no student class
     */
    ClassModel model(String internalName) {
        return classes.get(internalName);
    }

    /**
     * @return all class files, sorted by the internal name of the class
     */
    Collection<ClassModel> models() {
        return classes.values();
    }

    /**
     * @param c the class
     * @param name the name of the method, {@code <init>} for a constructor
     * @param descriptor the parameter types and the return type, see {@link #descriptor(Executable)}
     * @return the method, or {@code null} if the class does not declare it
     */
    static MethodModel method(ClassModel c, String name, String descriptor) {
        for (MethodModel m : c.methods()) {
            if (m.methodName().equalsString(name) && m.methodType().equalsString(descriptor)) {
                return m;
            }
        }
        return null;
    }

    /**
     * @param c the class
     * @return the internal names of its superclass (if it has one) and then of its interfaces
     */
    static List<String> parents(ClassModel c) {
        List<String> parents = new ArrayList<>();
        c.superclass().ifPresent(s -> parents.add(s.asInternalName()));
        c.interfaces().forEach(i -> parents.add(i.asInternalName()));
        return parents;
    }

    /**
     * Searches a class, then its student superclasses and interfaces.
     *
     * @param type the internal name of a class
     * @param lookup what to look for in a class; it returns {@code null} if the class does not declare it
     * @return the first result, empty if no student class declares it
     */
    <R> Optional<R> nearest(String type, Function<ClassModel, R> lookup) {
        ClassModel c = model(type);
        if (c == null) {
            return Optional.empty();
        }
        R found = lookup.apply(c);
        if (found != null) {
            return Optional.of(found);
        }
        return parents(c).stream().flatMap(p -> nearest(p, lookup).stream()).findFirst();
    }

    /**
     * @param type the internal name of a class
     * @param name the name of a method, {@code <init>} for a constructor
     * @param descriptor the parameter types and the return type
     * @return the method that the class declares or inherits from the nearest student superclass or interface, or
     *         {@code null} if there is none
     */
    CodeCheck.Member findMethod(String type, String name, String descriptor) {
        return nearest(type, c -> {
            MethodModel method = method(c, name, descriptor);
            return method == null ? null : new CodeCheck.Member(c, method);
        }).orElse(null);
    }

    /**
     * @param sub the internal name of a class
     * @param type the internal name of a class or interface
     * @return whether both are the same or the first one extends or implements the second one, as far as this can be
     *         seen in the student's classes
     */
    boolean isSubtype(String sub, String type) {
        if (sub.equals(type)) {
            return true;
        }
        ClassModel c = model(sub);
        return c != null && parents(c).stream().anyMatch(p -> isSubtype(p, type));
    }

    /**
     * @param c a class
     * @return its internal name, e.g. {@code band/Drummer$Stick}
     */
    static String internalName(Class<?> c) {
        return c.getName().replace('.', '/');
    }

    /**
     * @param type a type
     * @return the internal name of a class or interface, the descriptor of another type
     */
    static String internalName(ClassDesc type) {
        String descriptor = type.descriptorString();
        return type.isClassOrInterface() ? descriptor.substring(1, descriptor.length() - 1) : descriptor;
    }

    /**
     * @param e a method or constructor
     * @return its descriptor, e.g. {@code (ILjava/lang/String;)V}
     */
    static String descriptor(Executable e) {
        Class<?> returnType = e instanceof Method m ? m.getReturnType() : void.class;
        return MethodType.methodType(returnType, e.getParameterTypes()).descriptorString();
    }
}
