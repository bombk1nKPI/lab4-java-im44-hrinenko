package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Simulated agencies and the retry decorator. */
class AgencySimulationTest {

    @Test
    void simulatedScoreIsDeterministicAndInRange() {
        var agency = new SimulatedCreditAgency("Bureau", SimulationSettings.reliable(Duration.ZERO));

        RiskScore first = agency.assess(TestData.VALID_REQUEST);
        RiskScore second = agency.assess(TestData.VALID_REQUEST);

        assertEquals(first, second);
        assertEquals("Bureau", first.agencyName());
        assertTrue(first.score() >= RiskScore.MIN_SCORE && first.score() <= RiskScore.MAX_SCORE);
    }

    @Test
    void simulatedLatencyStaysWithinBounds() {
        var settings = new SimulationSettings(Duration.ofMillis(40), Duration.ofMillis(60),
                0.0, 0.0, Duration.ofSeconds(1));
        var agency = new SimulatedCreditAgency("Bureau", settings);

        long start = System.nanoTime();
        agency.assess(TestData.VALID_REQUEST);
        long elapsedMs = Duration.ofNanos(System.nanoTime() - start).toMillis();

        assertTrue(elapsedMs >= 40 && elapsedMs < 500, "latency " + elapsedMs + " ms");
    }

    @Test
    void blacklistRateOneAlwaysBlacklists() {
        var settings = new SimulationSettings(Duration.ZERO, Duration.ZERO, 0.0, 1.0, Duration.ZERO);
        var agency = new SimulatedCreditAgency("Registry", settings);

        assertTrue(agency.assess(TestData.VALID_REQUEST).isBlacklisted());
    }

    @Test
    void failureRateOneAlwaysFailsWithIoCause() {
        var settings = new SimulationSettings(Duration.ZERO, Duration.ZERO, 1.0, 0.0,
                Duration.ofMillis(5));
        var agency = new SimulatedCreditAgency("Bureau", settings);

        for (int i = 0; i < 20; i++) {
            var error = assertThrows(BureauUnavailableException.class,
                    () -> agency.assess(TestData.VALID_REQUEST));
            assertEquals("Bureau", error.agencyName());
            assertTrue(error.getCause() instanceof ConnectException
                    || error.getCause() instanceof SocketTimeoutException, error.getCause().toString());
        }
    }

    @Test
    void interruptedCallFailsAndKeepsInterruptFlag() {
        var agency = new SimulatedCreditAgency("Bureau",
                SimulationSettings.reliable(Duration.ofSeconds(5)));
        Thread.currentThread().interrupt();
        try {
            var error = assertThrows(BureauUnavailableException.class,
                    () -> agency.assess(TestData.VALID_REQUEST));
            assertInstanceOf(InterruptedException.class, error.getCause());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted(); // clear the flag for other tests
        }
    }

    @Test
    void retryRecoversFromTransientFailure() {
        StubAgency flaky = StubAgency.flaky("Bureau", 700, 1);
        var retrying = new RetryingCreditAgency(flaky, 2);

        RiskScore score = retrying.assess(TestData.VALID_REQUEST);

        assertEquals(700, score.score());
        assertEquals(2, flaky.calls.get());
    }

    @Test
    void retryGivesUpAfterMaxAttempts() {
        StubAgency down = StubAgency.flaky("Bureau", 700, Integer.MAX_VALUE);
        var retrying = new RetryingCreditAgency(down, 3);

        var error = assertThrows(BureauUnavailableException.class,
                () -> retrying.assess(TestData.VALID_REQUEST));

        assertEquals(3, down.calls.get());
        assertEquals(1, error.getSuppressed().length);
    }

    @Test
    void retryDelegatesName() {
        StubAgency stub = StubAgency.scoring("Bureau", 500);
        assertSame("Bureau", new RetryingCreditAgency(stub, 1).name());
        assertThrows(IllegalArgumentException.class, () -> new RetryingCreditAgency(stub, 0));
    }

    @Test
    void factoryCreatesThreeNamedAgencies() {
        List<CreditAgency> agencies =
                CreditAgencies.simulated(SimulationSettings.reliable(Duration.ZERO), 2);

        assertEquals(List.of("Bureau CreditHistory", "BankInternalScoring", "BlacklistRegistry"),
                agencies.stream().map(CreditAgency::name).toList());
    }

    @Test
    void settingsRejectInvalidValues() {
        Duration ms = Duration.ofMillis(1);
        assertThrows(IllegalArgumentException.class,
                () -> new SimulationSettings(Duration.ofMillis(10), ms, 0, 0, ms));
        assertThrows(IllegalArgumentException.class,
                () -> new SimulationSettings(ms, ms, 1.5, 0, ms));
        assertThrows(IllegalArgumentException.class,
                () -> new SimulationSettings(ms, ms, 0, Double.NaN, ms));
        assertThrows(IllegalArgumentException.class,
                () -> new SimulationSettings(ms.negated(), ms, 0, 0, ms));
    }
}
