package io.github.valentinherrmann.levenshtein;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DynamicTest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Utility class for generating structural validation tests using wrapper objects.
 * Provides methods to create JUnit DynamicTests that verify class structures with various levels of detail.
 *
 * <p>Student code is only touched inside the executables of the generated tests (never while the list of
 * tests is built), so every check runs under the supervision of the enclosing Ares test.</p>
 */
public final class StructuralLevenshtein {

    private StructuralLevenshtein() {
    }

    /**
     * Enumeration defining the level of detail for structural test generation.
     */
    public enum DetailLevel {
        /** Creates a single test for all structural elements */
        ONE_FOR_EVERYTHING,
        /** Creates one test per class, including all its members */
        ONE_PER_CLASS,
        /** Creates separate tests for class, constructors, attributes, and methods */
        ONE_PER_MEMBER_CATEGORY,
        /** Creates individual tests for each member */
        ONE_PER_MEMBER
    }

    /**
     * Template method for structural testing that checks wrapper existence states.
     * Collects all wrappers with MISSING or DEVIATES states and fails if any are found.
     * Only a wrapper that was checked and matches exactly passes: a wrapper whose check itself fails unexpectedly,
     * or that is still unchecked afterwards, is reported instead of passing or aborting the whole test.
     * If more than one wrapper is checked, the message starts with the number of correct ones
     * ({@link Messages#GROUP_VERDICT}).
     *
     * @param wrappers the list of wrappers to verify
     */
    public static void structuralTestTemplate(List<? extends Wrapper<?>> wrappers) {
        List<String> msg = new ArrayList<>();
        for(Wrapper<?> wrap : wrappers) {
            try {
                if (wrap.getOverallExistence() != WrapperProperty.Existence.EXACT) {
                    msg.add(wrap.toString());
                }
            }
            catch (Throwable t) {
                Invocations.rethrowIfCritical(t);
                msg.add(Messages.WRAPPER_CHECK_FAILED.format(wrap.getParentClassWrapper().getExpectedName(),
                        wrap.expectedToString(), Invocations.describe(t)));
            }
        }
        if (wrappers.size() > 1 && !msg.isEmpty()) {
            // first: a long message may be cut at its end; every incorrect wrapper added exactly one entry
            msg.addFirst(Messages.GROUP_VERDICT.format(wrappers.size(), wrappers.size() - msg.size()) + "\n");
        }
        if (!msg.isEmpty()) {
            // not withFailMessage: it would turn "%n" of a hint or of student text into a line break
            Assertions.fail("\n"+String.join("\n", msg)+"\n");
        }
    }

    /**
     * Factory method for creating dynamic structural tests based on class wrappers.
     * Generates JUnit DynamicTests organized according to the specified detail level, in a deterministic order.
     * Groups without wrappers (e.g. {@code Attributes[X]} for a class without attributes) get no test, because
     * such a test would always pass, also for an untouched template.
     *
     * @param detailsLevel the level of detail for test organization
     * @param classWrappers the class wrappers to generate tests for
     * @return a list of DynamicTest objects ready to be used in a @TestFactory method
     * @see #structuralTestFactory(DetailLevel, boolean, ClassWrapper[])
     */
    public static List<DynamicTest> structuralTestFactory(DetailLevel detailsLevel, ClassWrapper<?>... classWrappers) {
        return structuralTestFactory(detailsLevel, true, classWrappers);
    }

    /**
     * Like {@link #structuralTestFactory(DetailLevel, ClassWrapper[])}, but chooses whether groups without wrappers
     * get a test.
     *
     * @param detailsLevel the level of detail for test organization
     * @param skipEmpty {@code true} (default of the other overload): no test for a group without wrappers;
     *                  {@code false}: such a group gets a test that always passes (the previous behaviour)
     * @param classWrappers the class wrappers to generate tests for
     * @return a list of DynamicTest objects ready to be used in a @TestFactory method
     */
    public static List<DynamicTest> structuralTestFactory(DetailLevel detailsLevel, boolean skipEmpty,
                                                          ClassWrapper<?>... classWrappers) {
        Map<String,List<Wrapper<?>>> wrappers = new LinkedHashMap<>();
        switch (detailsLevel) {
            case ONE_FOR_EVERYTHING -> {
                List<Wrapper<?>> all = new ArrayList<>();
                for (ClassWrapper<?> classWrap : classWrappers) {
                    all.addAll(classAndMembers(classWrap));
                }
                put(wrappers, "Structural[all]", all);
            }
            case ONE_PER_CLASS -> {
                for (ClassWrapper<?> classWrap : classWrappers) {
                    put(wrappers, "Structural[" + classWrap.getExpectedName() + "]", classAndMembers(classWrap));
                }
            }
            case ONE_PER_MEMBER_CATEGORY -> {
                for (ClassWrapper<?> classWrap : classWrappers) {
                    String key = "[" + classWrap.getExpectedName() + "]";
                    put(wrappers, "Class" + key, List.of(classWrap));
                    put(wrappers, "Constructors" + key, new ArrayList<>(classWrap.getConstructorWrappers()));
                    put(wrappers, "Attributes" + key, new ArrayList<>(classWrap.getAttributeWrappers()));
                    put(wrappers, "Methods" + key, new ArrayList<>(classWrap.getMethodWrappers()));
                }
            }
            case ONE_PER_MEMBER -> {
                for (ClassWrapper<?> classWrap : classWrappers) {
                    String cls = classWrap.getExpectedName();
                    put(wrappers, "Class[" + cls + "]", List.of(classWrap));
                    for (Wrapper<?> constructor : classWrap.getConstructorWrappers()) {
                        put(wrappers, "Constructor[" + constructor.expectedToString() + "]", List.of(constructor));
                    }
                    for (Wrapper<?> attribute : classWrap.getAttributeWrappers()) {
                        put(wrappers, "Attribute[" + cls + "." + attribute.getExpectedName() + "]", List.of(attribute));
                    }
                    for (Wrapper<?> method : classWrap.getMethodWrappers()) {
                        put(wrappers, "Method[" + cls + "." + method.expectedToString() + "]", List.of(method));
                    }
                }
            }
            default -> throw new IllegalArgumentException("Unknown DetailLevel: " + detailsLevel);
        }

        List<DynamicTest> tests = new ArrayList<>();
        for(Map.Entry<String, List<Wrapper<?>>> x : wrappers.entrySet()) {
            List<Wrapper<?>> group = x.getValue();
            if (skipEmpty && group.isEmpty()) {
                continue;
            }
            tests.add(DynamicTest.dynamicTest(x.getKey(), () -> structuralTestTemplate(group)));
        }
        return tests;
    }

    private static List<Wrapper<?>> classAndMembers(ClassWrapper<?> classWrap) {
        List<Wrapper<?>> list = new ArrayList<>();
        list.add(classWrap);
        list.addAll(classWrap.getConstructorWrappers());
        list.addAll(classWrap.getAttributeWrappers());
        list.addAll(classWrap.getMethodWrappers());
        return list;
    }

    /** Adds a group; a duplicate name gets a numeric suffix instead of silently replacing the earlier group. */
    private static void put(Map<String, List<Wrapper<?>>> map, String key, List<Wrapper<?>> value) {
        String unique = key;
        for (int i = 2; map.containsKey(unique); i++) {
            unique = key + " #" + i;
        }
        map.put(unique, value);
    }
}
