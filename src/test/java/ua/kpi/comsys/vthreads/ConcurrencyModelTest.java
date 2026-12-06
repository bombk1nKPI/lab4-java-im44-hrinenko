package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Checks that each engine really uses the declared concurrency model and releases its threads.
 */
class ConcurrencyModelTest {

    private static final Duration DELAY = Duration.ofMillis(100);

    @Test
    void virtualThreadEngineRunsAgencyCallsOnVirtualThreads() {
        StubAgency agency = StubAgency.scoring("A", 700);
        try (var engine = new VirtualThreadScoringEngine(List.of(agency))) {
            engine.evaluateRequest(TestData.VALID_REQUEST);
        }
        assertEquals(Set.of(true), agency.virtualThreadFlags);
    }

    @Test
    void virtualThreadEngineServesTenThousandConcurrentBlockingRequests() {
        StubAgency a = StubAgency.slow("A", 700, DELAY);
        StubAgency b = StubAgency.slow("B", 700, DELAY);
        StubAgency c = StubAgency.slow("C", 700, DELAY);
        List<CreditRequest> requests = CreditRequestGenerator.generate(10_000, 1);
        var threadBean = ManagementFactory.getThreadMXBean();
        threadBean.resetPeakThreadCount();
        int baseline = threadBean.getThreadCount();

        try (var engine = new VirtualThreadScoringEngine(List.of(a, b, c))) {
            assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
                List<CompletableFuture<ScoringVerdict>> futures =
                        requests.stream().map(engine::submit).toList();
                CompletableFuture.allOf(futures.toArray(new CompletableFuture<?>[0])).join();
            });
        }

        // 30 000 blocking calls were in flight together...
        assertTrue(a.maxInFlight.get() > 1_000, "max in flight " + a.maxInFlight.get());
        // ...but only a handful of carrier (platform) threads were needed
        int extraPlatformThreads = threadBean.getPeakThreadCount() - baseline;
        int bound = Runtime.getRuntime().availableProcessors() + 16;
        assertTrue(extraPlatformThreads <= bound,
                "extra platform threads " + extraPlatformThreads + " > " + bound);
    }

    @Test
    void threadPoolEngineLimitsConcurrencyToPoolSize() {
        StubAgency agency = StubAgency.slow("A", 700, Duration.ofMillis(20));
        try (var engine = new ThreadPoolScoringEngine(List.of(agency), 3)) {
            List<CompletableFuture<ScoringVerdict>> futures = IntStream.range(0, 30)
                    .mapToObj(i -> engine.submit(TestData.VALID_REQUEST)).toList();
            CompletableFuture.allOf(futures.toArray(new CompletableFuture<?>[0])).join();
        }
        assertEquals(3, agency.maxInFlight.get());
        assertEquals(Set.of(false), agency.virtualThreadFlags);
        assertTrue(agency.threadNames.stream().allMatch(name -> name.startsWith("tp-io-")),
                agency.threadNames.toString());
    }

    @Test
    void completableFutureEngineDoesNotBlockTheCaller() {
        StubAgency agency = StubAgency.slow("A", 700, Duration.ofMillis(300));
        try (var engine = new CompletableFutureScoringEngine(List.of(agency), 4)) {
            long start = System.nanoTime();
            CompletableFuture<ScoringVerdict> future = engine.submit(TestData.VALID_REQUEST);
            long submitMs = Duration.ofNanos(System.nanoTime() - start).toMillis();

            assertTrue(submitMs < 200, "submit blocked for " + submitMs + " ms");
            assertFalse(future.isDone());
            assertEquals(700, future.join().finalScore());
        }
        assertEquals(Set.of(false), agency.virtualThreadFlags);
        assertTrue(agency.threadNames.stream().allMatch(name -> name.startsWith("cf-io-")),
                agency.threadNames.toString());
    }

    @Test
    void enginesReleaseAllPlatformThreadsOnClose() throws InterruptedException {
        List<CreditAgency> agencies = List.of(StubAgency.scoring("A", 700));
        for (ScoringApproach approach : List.of(ScoringApproach.THREAD_POOL,
                ScoringApproach.COMPLETABLE_FUTURE)) {
            try (var engine = approach.create(agencies, 5, 5)) {
                IntStream.range(0, 50).mapToObj(i -> engine.submit(TestData.VALID_REQUEST))
                        .forEach(CompletableFuture::join);
            }
        }
        Thread.sleep(100);
        boolean leaked = Thread.getAllStackTraces().keySet().stream()
                .map(Thread::getName)
                .anyMatch(name -> name.startsWith("tp-") || name.startsWith("cf-io-"));
        assertFalse(leaked, "engine threads still alive after close()");
    }

    @Test
    void interruptedCallerCancelsInFlightAgencyCalls() throws Exception {
        StubAgency slow = StubAgency.slow("A", 700, Duration.ofSeconds(10));
        try (var engine = new VirtualThreadScoringEngine(List.of(slow))) {
            Thread caller = Thread.ofVirtual().start(() -> {
                try {
                    engine.evaluateRequest(TestData.VALID_REQUEST);
                } catch (RuntimeException expected) {
                    // CancellationException after interruption
                }
            });
            Thread.sleep(100);
            caller.interrupt();
            assertTrue(caller.join(Duration.ofSeconds(2)), "caller did not stop after interrupt");
        }
        assertEquals(0, slow.inFlight.get(), "agency call kept running after cancellation");
    }
}
