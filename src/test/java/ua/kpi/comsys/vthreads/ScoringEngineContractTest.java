package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Behaviour every engine must share, regardless of its concurrency model.
 */
class ScoringEngineContractTest {

    private static ConcurrentScoringEngine engine(ScoringApproach approach,
                                                  List<CreditAgency> agencies) {
        return approach.create(agencies, 4, 16);
    }

    private static List<CreditAgency> agencies(CreditAgency... agencies) {
        return List.of(agencies);
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void approvesWhenAverageReachesThreshold(ScoringApproach approach) {
        try (var engine = engine(approach, agencies(StubAgency.scoring("A", 600),
                StubAgency.scoring("B", 700), StubAgency.scoring("C", 652)))) {

            ScoringVerdict verdict = engine.evaluateRequest(TestData.VALID_REQUEST);

            assertEquals(650, verdict.finalScore());
            assertTrue(verdict.approved());
            assertEquals(TestData.VALID_REQUEST, verdict.request());
            assertTrue(verdict.traceId().startsWith("TRACE-FIN-"));
            assertTrue(verdict.processingTimeMs() >= 0);
        }
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void rejectsBelowThreshold(ScoringApproach approach) {
        try (var engine = engine(approach, agencies(StubAgency.scoring("A", 649),
                StubAgency.scoring("B", 649), StubAgency.scoring("C", 649)))) {

            ScoringVerdict verdict = engine.evaluateRequest(TestData.VALID_REQUEST);

            assertEquals(649, verdict.finalScore());
            assertFalse(verdict.approved());
        }
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void blacklistFromAnyAgencyRejectsWithZeroScore(ScoringApproach approach) {
        try (var engine = engine(approach, agencies(StubAgency.scoring("A", 850),
                StubAgency.scoring("B", 850), StubAgency.blacklisting("Registry", 850)))) {

            ScoringVerdict verdict = engine.evaluateRequest(TestData.VALID_REQUEST);

            assertEquals(0, verdict.finalScore());
            assertFalse(verdict.approved());
            assertEquals(0, engine.failSafeRejections());
        }
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void invalidRequestThrowsIllegalArgumentException(ScoringApproach approach) {
        StubAgency agency = StubAgency.scoring("A", 700);
        try (var engine = engine(approach, agencies(agency))) {
            assertThrows(IllegalArgumentException.class,
                    () -> engine.evaluateRequest(TestData.request("12345", "5000.00", 12)));
            assertThrows(IllegalArgumentException.class,
                    () -> engine.evaluateRequest(TestData.request("1234567890", "10.00", 12)));
            assertThrows(IllegalArgumentException.class,
                    () -> engine.evaluateRequest(TestData.request("1234567890", "5000.00", 0)));
            assertThrows(IllegalArgumentException.class, () -> engine.evaluateRequest(null));
            assertEquals(0, agency.calls.get(), "agencies must not be called for invalid input");
        }
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void submitCompletesExceptionallyForInvalidRequest(ScoringApproach approach) {
        try (var engine = engine(approach, agencies(StubAgency.scoring("A", 700)))) {
            CompletableFuture<ScoringVerdict> future =
                    engine.submit(TestData.request("abc", "5000.00", 12));

            var error = assertThrows(ExecutionException.class, future::get);
            assertInstanceOf(IllegalArgumentException.class, error.getCause());
        }
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void unavailableAgencyLeadsToFailSafeRejection(ScoringApproach approach) {
        StubAgency down = StubAgency.flaky("Down", 850, Integer.MAX_VALUE);
        try (var engine = engine(approach, agencies(StubAgency.scoring("A", 850),
                new RetryingCreditAgency(down, 2), StubAgency.scoring("C", 850)))) {

            ScoringVerdict verdict = engine.evaluateRequest(TestData.VALID_REQUEST);

            assertFalse(verdict.approved());
            assertEquals(0, verdict.finalScore());
            assertEquals(1, engine.failSafeRejections());
            assertEquals(2, down.calls.get(), "one retry expected");
        }
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void transientFailureIsRetriedTransparently(ScoringApproach approach) {
        StubAgency flaky = StubAgency.flaky("Flaky", 700, 1);
        try (var engine = engine(approach, agencies(StubAgency.scoring("A", 700),
                new RetryingCreditAgency(flaky, 2), StubAgency.scoring("C", 700)))) {

            ScoringVerdict verdict = engine.evaluateRequest(TestData.VALID_REQUEST);

            assertTrue(verdict.approved());
            assertEquals(700, verdict.finalScore());
            assertEquals(0, engine.failSafeRejections());
        }
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void agenciesArePolledInParallel(ScoringApproach approach) {
        Duration delay = Duration.ofMillis(300);
        try (var engine = engine(approach, agencies(StubAgency.slow("A", 700, delay),
                StubAgency.slow("B", 700, delay), StubAgency.slow("C", 700, delay)))) {

            ScoringVerdict verdict = engine.evaluateRequest(TestData.VALID_REQUEST);

            // sequential polling would take >= 900 ms
            assertTrue(verdict.processingTimeMs() >= 300 && verdict.processingTimeMs() < 800,
                    "processing took " + verdict.processingTimeMs() + " ms");
        }
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void handlesManyConcurrentSubmissions(ScoringApproach approach) {
        List<CreditRequest> requests = CreditRequestGenerator.generate(500, 7);
        List<CreditAgency> agencies =
                CreditAgencies.simulated(SimulationSettings.reliable(Duration.ofMillis(1)), 1);
        try (var engine = engine(approach, agencies)) {
            List<CompletableFuture<ScoringVerdict>> futures =
                    requests.stream().map(engine::submit).toList();

            assertTimeoutPreemptively(Duration.ofSeconds(30),
                    () -> CompletableFuture.allOf(futures.toArray(new CompletableFuture<?>[0])).join());
            for (int i = 0; i < requests.size(); i++) {
                assertEquals(requests.get(i), futures.get(i).join().request());
            }
        }
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void allApproachesProduceTheSameDecisions(ScoringApproach approach) {
        List<CreditRequest> requests = CreditRequestGenerator.generate(50, 11);
        var settings = new SimulationSettings(Duration.ZERO, Duration.ZERO, 0.0, 0.1, Duration.ZERO);
        List<CreditAgency> agencies = CreditAgencies.simulated(settings, 1);

        List<String> expected;
        try (var reference = new ThreadPoolScoringEngine(agencies, 2)) {
            expected = requests.stream().map(reference::evaluateRequest)
                    .map(v -> v.finalScore() + ":" + v.approved()).toList();
        }
        try (var engine = engine(approach, agencies)) {
            List<String> actual = requests.stream().map(engine::evaluateRequest)
                    .map(v -> v.finalScore() + ":" + v.approved()).toList();
            assertEquals(expected, actual);
        }
    }

    @ParameterizedTest
    @EnumSource(ScoringApproach.class)
    void closeIsIdempotentAndRejectsNewWork(ScoringApproach approach) {
        var engine = engine(approach, agencies(StubAgency.scoring("A", 700)));
        engine.close();
        engine.close();

        CompletableFuture<ScoringVerdict> future = engine.submit(TestData.VALID_REQUEST);
        assertTrue(future.isCompletedExceptionally());
    }
}
