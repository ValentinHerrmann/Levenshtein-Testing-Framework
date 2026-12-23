package io.github.valentinherrmann.levenshtein;

import static io.github.valentinherrmann.levenshtein.WrapperProperty.Existence.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link LevenshteinSettings#setGettersSettersAcceptOtherNames(boolean)}. */
class OtherAccessorNamesTest {

    static class Accessors extends MethodWrapperTest.W<Object> {
        Accessors(String name) {
            super("AccessorFixtures$" + name, "public", "static");
        }

        MethodWrapper<Object, Object> getter(String name, Class<?> type) {
            @SuppressWarnings("unchecked")
            Class<Object> result = (Class<Object>) type;
            return new MethodWrapper<>(this, name, result, "public");
        }

        MethodWrapper<Object, Void> setter(String name, Class<?> type) {
            return new MethodWrapper<>(this, name, void.class, new Class<?>[]{type}, "public");
        }
    }

    static class RenamedSpec extends Accessors {
        final AttributeWrapper<Object, Double> price = new AttributeWrapper<>(this, "price", double.class, "private");
        final MethodWrapper<Object, Object> getPrice = getter("getPrice", double.class);
        final MethodWrapper<Object, Void> setPrice = setter("setPrice", double.class);
        final MethodWrapper<Object, Object> isOpen = getter("isOpen", boolean.class);
        final MethodWrapper<Object, Void> setOpen = setter("setOpen", boolean.class);
        final MethodWrapper<Object, Object> getName = getter("getName", String.class);
        final MethodWrapper<Object, Object> getTown = getter("getTown", String.class);
        final MethodWrapper<Object, Object> twice = getter("twice", double.class);

        RenamedSpec() {
            super("Renamed");
        }
    }

    /** Two expected methods, one of them named like the other one's common name. */
    static class TwoWrappers extends Accessors {
        final MethodWrapper<Object, Object> getPrice = getter("getPrice", double.class);
        final MethodWrapper<Object, Object> isPrice = getter("isPrice", double.class);

        TwoWrappers() {
            super("Renamed");
        }
    }

    /** Another wrapper expects an overload with the common name of the setter. */
    static class Overload extends Accessors {
        final MethodWrapper<Object, Void> priceOfYears = setter("price", String.class);
        final MethodWrapper<Object, Void> setPrice = setter("setPrice", double.class);

        Overload() {
            super("Renamed");
        }
    }

    static class WrongType extends Accessors {
        final AttributeWrapper<Object, Double> price = new AttributeWrapper<>(this, "price", double.class, "private");
        final MethodWrapper<Object, Object> getPrice = getter("getPrice", double.class);
        final MethodWrapper<Object, Void> setPrice = setter("setPrice", double.class);

        WrongType() {
            super("WrongTypeAndName");
        }
    }

    static class ExtraMethod extends Accessors {
        final AttributeWrapper<Object, Double> price = new AttributeWrapper<>(this, "price", double.class, "private");
        final MethodWrapper<Object, Object> getPrice = getter("getPrice", double.class);
        final MethodWrapper<Object, Void> setPrice = setter("setPrice", double.class);

        ExtraMethod() {
            super("WrongTypeAndExtraMethod");
        }
    }

    @BeforeEach
    void settings() {
        LevenshteinSettings.setLanguage(LevenshteinSettings.Language.ENGLISH);
        LevenshteinSettings.setGettersSettersAcceptOtherNames(true);
    }

    @AfterEach
    void resetSettings() {
        LevenshteinSettings.reset();
    }

    private static void missing(MethodWrapper<?, ?> method) {
        assertThat(method.getOverallExistence()).isEqualTo(MISSING);
        assertThat(method.actualMethod()).isNull();
    }

    private static void foundAs(MethodWrapper<?, ?> method, String name) {
        assertThat(method.getActualName()).isEqualTo(name);
        assertThat(method.getOverallExistence()).isEqualTo(DEVIATES);
    }

    @Test
    void offByDefault() {
        LevenshteinSettings.setGettersSettersAcceptOtherNames(false);
        RenamedSpec spec = new RenamedSpec();
        missing(spec.getPrice);
        assertThat(spec.getPrice.toString()).isEqualTo("""
                \u274c MISSING in AccessorFixtures$Renamed \u274c
                Other tests that need this element fail as well.
                Expect:\tpublic double getPrice()
                Closest:\tisPrice() (38 % of the name differs, up to 20 % counts as a typo)
                """);
        missing(spec.setPrice);
        assertThatThrownBy(() -> spec.testGettersSetters(spec.price, spec.getPrice, spec.setPrice))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("setPrice(double) in class AccessorFixtures$Renamed is not implemented");
    }

    @Test
    void commonNamesDeviate() {
        RenamedSpec spec = new RenamedSpec();
        foundAs(spec.getPrice, "isPrice");
        foundAs(spec.setPrice, "price");
        foundAs(spec.isOpen, "getOpen");
        foundAs(spec.getName, "name");
        foundAs(spec.getTown, "town");
    }

    @Test
    void behaviourTestsUseTheMethod() {
        RenamedSpec spec = new RenamedSpec();
        spec.testGettersSetters(spec.price, spec.getPrice, spec.setPrice);
        spec.setPrice.invoke(4.0);
        assertThat(spec.getPrice.invoke()).isEqualTo(4.0);
        assertThat(spec.getPrice.toString()).contains("Expect:\tpublic double getPrice()\n",
                "Actual:\tpublic double isPrice()\n");
        assertThatThrownBy(() -> StructuralLevenshtein.structuralTestTemplate(List.of(spec.getPrice)))
                .isInstanceOf(AssertionError.class).hasMessageContaining("isPrice()");
    }

    @Test
    void severalCandidatesAreAmbiguous() {
        missing(new Accessors("Ambiguous").getter("getPrice", double.class));
    }

    @Test
    void typesMustBeExact() {
        missing(new Accessors("Renamed").getter("getRate", double.class));
        missing(new Accessors("Ambiguous").setter("setSize", int.class));
    }

    @Test
    void onlyGettersAndSettersHaveOtherNames() {
        Accessors spec = new Accessors("NoAccessors");
        missing(spec.getter("issue", int.class));
        missing(spec.getter("getaway", int.class));
        missing(new MethodWrapper<>(spec, "getPrice", double.class, new Class<?>[]{int.class}, "public"));
        missing(spec.getter("getPrice", void.class));
        missing(new MethodWrapper<>(spec, "setCost", double.class, new Class<?>[]{double.class}, "public"));
    }

    @Test
    void methodOfAnotherWrapperIsNotTaken() {
        TwoWrappers first = new TwoWrappers();
        missing(first.getPrice);
        assertThat(first.isPrice.getActualName()).isEqualTo("isPrice");
        TwoWrappers second = new TwoWrappers();
        assertThat(second.isPrice.getActualName()).isEqualTo("isPrice");
        missing(second.getPrice);
    }

    @Test
    void methodOfANameAnotherWrapperExpectsIsNotTaken() {
        Overload spec = new Overload();
        missing(spec.setPrice);
        missing(spec.priceOfYears);
    }

    @Test
    void closerNameWins() {
        foundAs(new Accessors("Closer").getter("getPrice", double.class), "getPrize");
    }

    @Test
    void caseDoesNotMatter() {
        Accessors spec = new Accessors("LowerCase");
        foundAs(spec.getter("getX", int.class), "getx");
        foundAs(spec.setter("setX", int.class), "setx");
    }

    @Test
    void staticMethodIsAlsoAnUnexpectedModifier() {
        MethodWrapper<Object, Object> getPrice = new Accessors("Static").getter("getPrice", double.class);
        foundAs(getPrice, "price");
        assertThat(getPrice.toString()).contains("unexpected modifier: static");
    }

    @Test
    void anotherNameAndAnotherTypeStayMissing() {
        WrongType spec = new WrongType();
        missing(spec.getPrice);
        missing(spec.setPrice);
        assertThatThrownBy(() -> spec.testGettersSetters(spec.price, spec.getPrice, spec.setPrice))
                .isInstanceOf(AssertionError.class).hasMessageContaining("is not implemented as expected");
    }

    @Test
    void sharedOtherTypeIsStillUsed() {
        for (boolean acceptOtherNames : new boolean[]{false, true}) {
            LevenshteinSettings.setGettersSettersAcceptOtherNames(acceptOtherNames);
            ExtraMethod spec = new ExtraMethod();
            spec.testGettersSetters(spec.price, spec.getPrice, spec.setPrice);
            spec.testGettersSetters(spec.price, spec.setPrice);
            spec.testGetter(spec.price, spec.getPrice);
        }
        // the setter wrapper itself still uses the method with the expected type
        foundAs(new ExtraMethod().setPrice, "price");
    }

    @Test
    void mockOverridesTheMethodFound() {
        RenamedSpec spec = new RenamedSpec();
        Object mock = spec.mock().returning(spec.getPrice, 9.0).obj();
        assertThat(spec.twice.invokeOnSpecificObject(mock)).isEqualTo(18.0);
    }
}
