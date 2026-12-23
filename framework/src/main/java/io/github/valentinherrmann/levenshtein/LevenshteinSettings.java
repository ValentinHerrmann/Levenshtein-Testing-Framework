package io.github.valentinherrmann.levenshtein;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runtime configuration of the Levenshtein Testing Framework.
 *
 * <p>All values are read when they are needed, never inlined at compile time, so an exam repository
 * configures the framework from its own test code, typically in a static initializer or a
 * {@code @BeforeAll} method of the test class. Do not change them inside a test method or {@code @BeforeEach}:
 * {@link LevenshteinTest} looks up the attribute wrappers before each test (see {@link StaticStateReset}), and
 * every wrapper looks up its element only once.</p>
 *
 * <pre>{@code
 * static {
 *     LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
 *     LevenshteinSettings.setMethodNameDeviationThreshold(15);
 * }
 * }</pre>
 *
 * <h2>Levenshtein distance thresholds</h2>
 * <p>Thresholds are percentages (0-100) of the length of the longer name. A name is accepted as a
 * deviation when {@code distance * 100 / max(expected.length(), actual.length()) <= threshold}.</p>
 * <pre>{@code
 * // threshold 20:
 * "price"          vs "pric"           -> 1 * 100 / 5  = 20.0 %  -> DEVIATES
 * "calculateCost"  vs "calculateCots"  -> 2 * 100 / 13 = 15.4 %  -> DEVIATES
 * "Car"            vs "Cra"            -> 2 * 100 / 3  = 66.7 %  -> MISSING
 * }</pre>
 * <ul>
 *   <li><b>0</b> - no tolerance, exact names required</li>
 *   <li><b>10</b> - strict, single typos in long names only</li>
 *   <li><b>20</b> - moderate (default)</li>
 *   <li><b>30+</b> - lenient, may bind unrelated members</li>
 * </ul>
 *
 * <h2>Timeouts</h2>
 * <p>Timeouts are not configured here. {@link LevenshteinTest} carries a default
 * {@code @StrictTimeout}; put an explicit {@code @StrictTimeout} on the test class or method to override it.</p>
 */
public final class LevenshteinSettings {

    /**
     * Supported languages for assertion and feedback messages.
     */
    public enum Language { DEUTSCH, ENGLISH }

    /**
     * How modifiers of the student's element that the test does not expect are treated.
     */
    public enum UnexpectedModifiers {
        /**
         * Like before 2026.11.1: only an unexpected {@code static} of attributes and methods is reported, and a
         * missing expected {@code static} makes the element missing. (Implicit modifiers, e.g. of enum constants,
         * and bits that are no modifiers, e.g. varargs, are no longer reported in this mode either.)
         */
        IGNORE,
        /**
         * Default: every modifier that is neither expected, optional ({@code "final?"}) nor implicit is a
         * deviation, and a missing expected {@code static} is a deviation as well.
         */
        DEVIATE
    }

    /** The kinds of elements for {@link #setModifierHint(ElementKind, String, String)}. */
    public enum ElementKind {
        /** Classes, interfaces, enums and records. */
        CLASS,
        /** Constructors. */
        CONSTRUCTOR,
        /** Attributes. */
        ATTRIBUTE,
        /** Methods. */
        METHOD
    }

    /** Default threshold (percent) for all name deviations. */
    public static final int DEFAULT_THRESHOLD = 20;

    private static volatile Language language = Language.DEUTSCH;
    private static volatile int classNameDeviationThreshold = DEFAULT_THRESHOLD;
    private static volatile int methodNameDeviationThreshold = DEFAULT_THRESHOLD;
    private static volatile int attributeNameDeviationThreshold = DEFAULT_THRESHOLD;
    private static volatile boolean gettersSettersRequireSameObject = false;
    private static volatile boolean gettersSettersAcceptOtherNames = false;
    private static volatile UnexpectedModifiers unexpectedModifiers = UnexpectedModifiers.DEVIATE;
    private static volatile boolean newDefaultObjectPerTest = true;
    private static volatile boolean redeclaredAttributesDeviate = false;

    /** Default number of decimals of {@code double} and {@code float} values in failure messages. */
    public static final int DEFAULT_DECIMALS = 2;

    private static volatile int decimals = DEFAULT_DECIMALS;

    private static final Map<String, String> modifierHints = new ConcurrentHashMap<>();

    private LevenshteinSettings() {
    }

    /** @return the language of messages shown to students (default {@link Language#DEUTSCH}) */
    public static Language getLanguage() {
        return language;
    }

    /** @param newLanguage the language of messages shown to students */
    public static void setLanguage(Language newLanguage) {
        if (newLanguage == null) {
            throw new IllegalArgumentException("language must not be null");
        }
        language = newLanguage;
    }

    /** @return maximum deviation (percent) accepted for class names */
    public static int getClassNameDeviationThreshold() {
        return classNameDeviationThreshold;
    }

    /** @param threshold maximum deviation (percent, 0-100) accepted for class names */
    public static void setClassNameDeviationThreshold(int threshold) {
        classNameDeviationThreshold = checkThreshold(threshold);
    }

    /** @return maximum deviation (percent) accepted for method names */
    public static int getMethodNameDeviationThreshold() {
        return methodNameDeviationThreshold;
    }

    /** @param threshold maximum deviation (percent, 0-100) accepted for method names */
    public static void setMethodNameDeviationThreshold(int threshold) {
        methodNameDeviationThreshold = checkThreshold(threshold);
    }

    /** @return maximum deviation (percent) accepted for attribute names */
    public static int getAttributeNameDeviationThreshold() {
        return attributeNameDeviationThreshold;
    }

    /** @param threshold maximum deviation (percent, 0-100) accepted for attribute names */
    public static void setAttributeNameDeviationThreshold(int threshold) {
        attributeNameDeviationThreshold = checkThreshold(threshold);
    }

    /**
     * @return whether {@code testGettersSetters} requires the getter/setter to keep the same object for
     *         reference values (default {@code false}: equal content is enough)
     * @see #setGettersSettersRequireSameObject(boolean)
     */
    public static boolean isGettersSettersRequireSameObject() {
        return gettersSettersRequireSameObject;
    }

    /**
     * Chooses how {@code testGettersSetters} compares the value it set with the value it reads back.
     * {@code false} (default): equal content is enough ({@link java.util.Objects#deepEquals(Object, Object)}, and
     * the text of a {@link StringBuilder}), so a getter or setter may store or return a copy, e.g. of an array.
     * {@code true}: for reference values the very same object is required ({@code ==}), so a copy fails.
     * In both cases the student code gets a copy of each array, {@link StringBuilder} and {@link StringBuffer} sample,
     * whose content must be stored or returned unchanged.
     * Primitives, their wrappers, strings and enums are always compared by value.
     *
     * @param requireSameObject whether the same object is required for reference values
     */
    public static void setGettersSettersRequireSameObject(boolean requireSameObject) {
        gettersSettersRequireSameObject = requireSameObject;
    }

    /**
     * @return whether a getter or setter may be found under another common name (default {@code false})
     * @see #setGettersSettersAcceptOtherNames(boolean)
     */
    public static boolean isGettersSettersAcceptOtherNames() {
        return gettersSettersAcceptOtherNames;
    }

    /**
     * Chooses whether an expected getter or setter that is not found by its name may be found under another common
     * name for the same attribute. For {@code getPrice()} these are {@code price()} and {@code isPrice()}, for
     * {@code isOpen()} {@code open()} and {@code getOpen()}, for {@code setPrice(double)} {@code price(double)};
     * upper and lower case do not matter. The types must be exactly the expected ones, the method must not belong to
     * another method wrapper of the class, and there must be exactly one such method. The method is then a
     * deviation: its structural test fails, behaviour tests use it.
     * {@code false} (default): such a method is missing.
     * Set it before the wrappers are checked, e.g. in a static initializer or {@code @BeforeAll}.
     *
     * @param acceptOtherNames whether other common names are accepted
     */
    public static void setGettersSettersAcceptOtherNames(boolean acceptOtherNames) {
        gettersSettersAcceptOtherNames = acceptOtherNames;
    }

    /**
     * @return whether an attribute that a subclass declares again is a deviation (default {@code false})
     * @see #setRedeclaredAttributesDeviate(boolean)
     */
    public static boolean isRedeclaredAttributesDeviate() {
        return redeclaredAttributesDeviate;
    }

    /**
     * Chooses what happens if the student's class declares an attribute again that its superclass already has, although
     * the test expects it in the superclass only. The class then has two attributes of that name, and the methods of the
     * subclass do not see the value of the superclass attribute.
     * {@code false} (default): it is ignored like every additional member. {@code true}: the class deviates (its
     * structural test fails and names the attribute), and {@link AttributeWrapper#setValue(Object, Object)} writes both
     * attributes, so behaviour tests can go on. The superclass must be given as a wrapper with attribute wrappers.
     * Set it before the wrappers are checked, e.g. in a static initializer or {@code @BeforeAll}.
     *
     * @param deviate whether an attribute declared again is a deviation
     */
    public static void setRedeclaredAttributesDeviate(boolean deviate) {
        redeclaredAttributesDeviate = deviate;
    }

    /**
     * @return how unexpected modifiers are treated (default {@link UnexpectedModifiers#DEVIATE})
     */
    public static UnexpectedModifiers getUnexpectedModifiers() {
        return unexpectedModifiers;
    }

    /**
     * Chooses how modifiers that the test does not expect are treated, see {@link UnexpectedModifiers}.
     * Set it before the wrappers are checked, e.g. in a static initializer or {@code @BeforeAll}.
     *
     * @param mode {@link UnexpectedModifiers#DEVIATE} (default) or {@link UnexpectedModifiers#IGNORE}
     */
    public static void setUnexpectedModifiers(UnexpectedModifiers mode) {
        if (mode == null) {
            throw new IllegalArgumentException("mode must not be null");
        }
        unexpectedModifiers = mode;
    }

    /**
     * @return whether every test starts with a new default instance of each class wrapper (default {@code true})
     * @see #setNewDefaultObjectPerTest(boolean)
     */
    public static boolean isNewDefaultObjectPerTest() {
        return newDefaultObjectPerTest;
    }

    /**
     * Chooses how long the default instance of a class wrapper ({@link ClassWrapper#getObj()}, also used by
     * {@code invoke(...)} and {@code getValue()} without an object) is kept.
     * {@code true} (default): {@link LevenshteinTest} forgets it before each test, so an object that one test
     * changed cannot decide the result of the next.
     * {@code false}: it is kept until {@code forceNew} is requested, across tests.
     * An instance set with {@link ClassWrapper#setCachedObj(Object)} is kept in both cases.
     *
     * @param newObjectPerTest whether every test starts with a new default instance
     */
    public static void setNewDefaultObjectPerTest(boolean newObjectPerTest) {
        newDefaultObjectPerTest = newObjectPerTest;
    }

    /**
     * @return the number of decimals of {@code double} and {@code float} values in failure messages
     *         (default {@value #DEFAULT_DECIMALS})
     * @see Failure#format(Object)
     */
    public static int getDecimals() {
        return decimals;
    }

    /**
     * Sets the number of decimals of {@code double} and {@code float} values in failure messages, e.g. {@code 2}
     * shows {@code 31.25}. The decimal separator is always a dot, as in Java code.
     *
     * @param newDecimals the number of decimals (0-15)
     * @see Failure#format(Object)
     */
    public static void setDecimals(int newDecimals) {
        if (newDecimals < 0 || newDecimals > 15) {
            throw new IllegalArgumentException("decimals must be between 0 and 15, but was " + newDecimals);
        }
        decimals = newDecimals;
    }

    /**
     * Sets an explanation that the structural report shows below "missing modifier: ..." if an element of this kind
     * lacks the modifier, e.g. the convention of the course:
     * <pre>{@code
     * LevenshteinSettings.setModifierHint(ElementKind.ATTRIBUTE, "private", "Attribute sind immer private.");
     * }</pre>
     * The text is shown as it is, so write it in the language of the exam ({@link #setLanguage(Language)}). It is
     * not shown for unexpected modifiers, and not with {@link UnexpectedModifiers#IGNORE} for a missing
     * {@code static}: the element is then reported as missing, without modifier lines.
     *
     * @param kind the kind of element
     * @param modifier one modifier keyword, e.g. {@code "private"}
     * @param text the explanation; {@code null} or blank removes it
     * @throws IllegalArgumentException if the kind is null or the modifier is not a modifier keyword
     */
    public static void setModifierHint(ElementKind kind, String modifier, String text) {
        if (kind == null || modifier == null) {
            throw new IllegalArgumentException("kind and modifier must not be null");
        }
        Wrapper.bit(modifier); // rejects unknown keywords
        String key = kind + " " + modifier;
        if (text == null || text.isBlank()) {
            modifierHints.remove(key);
        }
        else {
            modifierHints.put(key, text);
        }
    }

    /** @return the hint for a missing modifier, or {@code null} */
    static String getModifierHint(ElementKind kind, String modifier) {
        return modifierHints.get(kind + " " + modifier);
    }

    /**
     * Restores all defaults (German messages, 20 % for every threshold, getter/setter values compared by content,
     * getters and setters only by their name, unexpected modifiers deviate, a new default instance per test,
     * attributes declared again are ignored, {@value #DEFAULT_DECIMALS} decimals, no modifier hints).
     */
    public static void reset() {
        language = Language.DEUTSCH;
        classNameDeviationThreshold = DEFAULT_THRESHOLD;
        methodNameDeviationThreshold = DEFAULT_THRESHOLD;
        attributeNameDeviationThreshold = DEFAULT_THRESHOLD;
        gettersSettersRequireSameObject = false;
        gettersSettersAcceptOtherNames = false;
        unexpectedModifiers = UnexpectedModifiers.DEVIATE;
        newDefaultObjectPerTest = true;
        redeclaredAttributesDeviate = false;
        decimals = DEFAULT_DECIMALS;
        modifierHints.clear();
    }

    private static int checkThreshold(int threshold) {
        if (threshold < 0 || threshold > 100) {
            throw new IllegalArgumentException("threshold must be between 0 and 100 (percent), was " + threshold);
        }
        return threshold;
    }
}
