package io.github.valentinherrmann.levenshtein;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import io.github.valentinherrmann.levenshtein.fixtures.StaticFixtures.Tools;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.platform.testkit.engine.EngineTestKit;

/**
 * When {@link StaticStateReset} ends static mocks in the life cycle of JUnit. The nested classes are run by the tests.
 */
class StaticMockLifecycleTest {

    private static final List<String> SEEN = new ArrayList<>();

    /** Replaces {@code normalise} until the reset ends the static mock. */
    private static void mockNormalise() {
        MockTest.W<Object> tools = new MockTest.W<>("StaticFixtures$Tools", MockTest.PKG, "public", "static");
        tools.mockStatic().returning(
                new MethodWrapper<>(tools, "normalise", String.class, new Class<?>[] {String.class}, "public", "static"),
                "mocked");
    }

    private static void see() {
        SEEN.add(Tools.normalise("a"));
    }

    private static List<String> run(Class<?> testClass, int tests) {
        SEEN.clear();
        EngineTestKit.engine("junit-jupiter").selectors(selectClass(testClass)).execute().testEvents()
                .assertStatistics(statistics -> statistics.succeeded(tests).failed(0));
        return List.copyOf(SEEN);
    }

    @ExtendWith(StaticStateReset.class)
    static class LeftOpenByATest {
        @Test
        void leavesAMockOpen() {
            mockNormalise();
            see();
        }

        @AfterAll
        static void afterTheTest() {
            see();
        }
    }

    @ExtendWith(StaticStateReset.class)
    static class LeftOpenBeforeAFactory {
        @BeforeAll
        static void mockBeforeAll() {
            mockNormalise();
        }

        @TestFactory
        List<DynamicTest> factory() {
            see();
            return List.of(DynamicTest.dynamicTest("original", StaticMockLifecycleTest::see));
        }
    }

    @ExtendWith(StaticStateReset.class)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    static class StartedByAFactory {
        @TestFactory
        @Order(1)
        List<DynamicTest> factory() {
            mockNormalise();
            return List.of(DynamicTest.dynamicTest("one", StaticMockLifecycleTest::see),
                    DynamicTest.dynamicTest("two", StaticMockLifecycleTest::see));
        }

        @AfterAll
        static void afterTheFactory() {
            see();
        }
    }

    @ExtendWith(StaticStateReset.class)
    static class CaseGroups {
        @TestFactory
        List<DynamicTest> factory() {
            return Failure.caseGroupTestFactory("testNormalise", mocked -> {
                if ((boolean) mocked) {
                    mockNormalise();
                }
                see();
            }, Failure.caseGroup("original", List.of(false)), Failure.caseGroup("mocked", List.of(true)));
        }

        @AfterAll
        static void afterTheFactory() {
            see();
        }
    }

    @Test
    void aMockThatATestLeftOpenEndsAfterTheTest() {
        assertThat(run(LeftOpenByATest.class, 1)).containsExactly("mocked", "a");
    }

    @Test
    void aFactoryStartsWithoutStaticMocks() {
        assertThat(run(LeftOpenBeforeAFactory.class, 1)).containsExactly("a", "a");
    }

    @Test
    void aMockOfAFactoryLastsForItsDynamicTests() {
        assertThat(run(StartedByAFactory.class, 2)).containsExactly("mocked", "mocked", "a");
    }

    @Test
    void theMockOfTheLastCaseGroupEndsAfterTheFactory() {
        assertThat(run(CaseGroups.class, 2)).containsExactly("a", "mocked", "a");
    }
}
