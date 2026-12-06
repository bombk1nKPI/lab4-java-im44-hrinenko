package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ScoringPolicyTest {

    private static List<RiskScore> scores(int a, int b, int c) {
        return List.of(new RiskScore("A", a, false), new RiskScore("B", b, false),
                new RiskScore("C", c, false));
    }

    @ParameterizedTest(name = "({0} + {1} + {2}) / 3 = {3}, approved = {4}")
    @CsvSource({
            "700, 700, 700, 700, true",
            "650, 650, 650, 650, true",
            "650, 650, 651, 650, true",
            "649, 650, 650, 649, false",
            "300, 850, 800, 650, true",
            "300, 300, 300, 300, false",
            "850, 850, 850, 850, true"})
    void averagesScoresAndAppliesThreshold(int a, int b, int c, int expectedScore,
                                           boolean expectedApproved) {
        ScoringVerdict verdict = ScoringPolicy.decide(TestData.VALID_REQUEST, scores(a, b, c), 5);

        assertEquals(expectedScore, verdict.finalScore());
        assertEquals(expectedApproved, verdict.approved());
        assertEquals(5, verdict.processingTimeMs());
        assertSame(TestData.VALID_REQUEST, verdict.request());
    }

    @Test
    void anyBlacklistZeroesScoreAndRejects() {
        List<RiskScore> scores = List.of(new RiskScore("A", 850, false),
                new RiskScore("B", 850, true), new RiskScore("C", 850, false));

        ScoringVerdict verdict = ScoringPolicy.decide(TestData.VALID_REQUEST, scores, 1);

        assertEquals(0, verdict.finalScore());
        assertFalse(verdict.approved());
    }

    @Test
    void traceIdHasPrefixAndUuid() {
        ScoringVerdict first = ScoringPolicy.decide(TestData.VALID_REQUEST, scores(700, 700, 700), 0);
        ScoringVerdict second = ScoringPolicy.decide(TestData.VALID_REQUEST, scores(700, 700, 700), 0);

        assertTrue(first.traceId().matches(
                "TRACE-FIN-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"),
                first.traceId());
        assertNotEquals(first.traceId(), second.traceId());
    }

    @Test
    void failSafeRejectionIsNeverApproved() {
        ScoringVerdict verdict = ScoringPolicy.failSafeRejection(TestData.VALID_REQUEST, 42);

        assertFalse(verdict.approved());
        assertEquals(0, verdict.finalScore());
        assertEquals(42, verdict.processingTimeMs());
        assertTrue(verdict.traceId().startsWith(ScoringPolicy.TRACE_PREFIX));
    }

    @Test
    void requiresAtLeastOneScore() {
        assertThrows(IllegalArgumentException.class,
                () -> ScoringPolicy.decide(TestData.VALID_REQUEST, List.of(), 0));
    }

    @Test
    void riskScoreRejectsOutOfRangeValues() {
        assertThrows(IllegalArgumentException.class, () -> new RiskScore("A", 299, false));
        assertThrows(IllegalArgumentException.class, () -> new RiskScore("A", 851, false));
        assertThrows(IllegalArgumentException.class, () -> new RiskScore(" ", 500, false));
        assertThrows(IllegalArgumentException.class, () -> new RiskScore(null, 500, false));
    }
}
