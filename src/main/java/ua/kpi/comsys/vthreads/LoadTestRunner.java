package ua.kpi.comsys.vthreads;

import java.io.PrintStream;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

/**
 * Runs the load test for one approach: warm-up phase, then the measured execution phase in
 * which all requests are submitted at once and processed concurrently.
 */
public final class LoadTestRunner {

    private static final Duration PROGRESS_INTERVAL = Duration.ofSeconds(10);

    private final ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();
    private final PrintStream out;
    private final Duration phaseTimeout;

    /**
     * Creates the runner.
     *
     * @param out          progress output
     * @param phaseTimeout maximum duration of one phase
     */
    public LoadTestRunner(PrintStream out, Duration phaseTimeout) {
        this.out = out;
        this.phaseTimeout = phaseTimeout;
    }

    /**
     * Measures one approach. The engine is created after the baseline is captured and closed
     * before the method returns.
     *
     * @param approach      measured approach
     * @param engineFactory creates the engine
     * @param warmup        warm-up requests (may be empty)
     * @param load          execution-phase requests
     * @return phase metrics
     */
    public BenchmarkResult measure(ScoringApproach approach,
                                   Supplier<ConcurrentScoringEngine> engineFactory,
                                   List<CreditRequest> warmup, List<CreditRequest> load) {
        settleHeap();
        int baselineThreads = threadBean.getThreadCount();
        long startedBefore = threadBean.getTotalStartedThreadCount();
        threadBean.resetPeakThreadCount();

        try (ConcurrentScoringEngine engine = engineFactory.get()) {
            if (!warmup.isEmpty()) {
                out.printf("    Warm-up phase: %,d requests%n", warmup.size());
                runPhase(engine, warmup);
            }
            long failSafeBefore = engine.failSafeRejections();
            settleHeap();
            long heapBaseline = PhaseMonitor.usedHeapBytes();

            out.printf("    Execution phase: %,d concurrent requests%n", load.size());
            PhaseOutcome outcome = runPhase(engine, load);

            int peakThreads = threadBean.getPeakThreadCount();
            long startedThreads = threadBean.getTotalStartedThreadCount() - startedBefore;
            double totalMs = outcome.elapsedNanos() / 1_000_000.0;
            long completedOk = outcome.approved() + outcome.rejected();

            return new BenchmarkResult(
                    approach,
                    engine.approachName(),
                    load.size(),
                    totalMs,
                    load.size() / (totalMs / 1000.0),
                    LatencyStats.fromNanos(outcome.latenciesNanos()),
                    completedOk == 0 ? 0 : (double) outcome.processingMsSum() / completedOk,
                    baselineThreads,
                    peakThreads,
                    startedThreads,
                    PhaseMonitor.toMegabytes(heapBaseline),
                    PhaseMonitor.toMegabytes(outcome.heapAfterBytes()),
                    PhaseMonitor.toMegabytes(outcome.heapPeakBytes()),
                    outcome.approved(),
                    outcome.rejected(),
                    engine.failSafeRejections() - failSafeBefore,
                    outcome.errors());
        }
    }

    private PhaseOutcome runPhase(ConcurrentScoringEngine engine, List<CreditRequest> requests) {
        int count = requests.size();
        long[] latencies = new long[count];
        CompletableFuture<?>[] tracked = new CompletableFuture<?>[count];
        LongAdder completed = new LongAdder();
        LongAdder approved = new LongAdder();
        LongAdder rejected = new LongAdder();
        LongAdder errors = new LongAdder();
        LongAdder processingMs = new LongAdder();

        PhaseMonitor monitor = new PhaseMonitor(completed, count, out, PROGRESS_INTERVAL);
        long elapsed;
        long heapAfter;
        try {
            long start = System.nanoTime();
            for (int i = 0; i < count; i++) {
                int index = i;
                long submittedAt = System.nanoTime();
                tracked[i] = engine.submit(requests.get(i)).whenComplete((verdict, failure) -> {
                    latencies[index] = System.nanoTime() - submittedAt;
                    if (failure != null) {
                        errors.increment();
                    } else {
                        (verdict.approved() ? approved : rejected).increment();
                        processingMs.add(verdict.processingTimeMs());
                    }
                    completed.increment();
                });
            }
            awaitAll(tracked);
            elapsed = System.nanoTime() - start;
            heapAfter = PhaseMonitor.usedHeapBytes();
        } finally {
            monitor.close();
        }
        return new PhaseOutcome(elapsed, latencies, approved.sum(), rejected.sum(), errors.sum(),
                processingMs.sum(), heapAfter, monitor.peakHeapBytes());
    }

    /** Waits for every request; the {@code allOf} join also publishes the latency array. */
    private void awaitAll(CompletableFuture<?>[] tracked) {
        try {
            CompletableFuture.allOf(tracked).get(phaseTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            // individual failures are already counted as errors
        } catch (TimeoutException e) {
            throw new IllegalStateException("Benchmark phase did not finish within " + phaseTimeout, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Benchmark interrupted", e);
        }
    }

    /** Asks the JVM to collect garbage so heap baselines are comparable between approaches. */
    private static void settleHeap() {
        System.gc();
        try {
            TimeUnit.MILLISECONDS.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private record PhaseOutcome(long elapsedNanos, long[] latenciesNanos, long approved,
                                long rejected, long errors, long processingMsSum,
                                long heapAfterBytes, long heapPeakBytes) {
    }
}
