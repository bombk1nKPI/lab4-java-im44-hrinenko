package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;

/**
 * Common part of all engines: agency list, fail-safe accounting, timing and idempotent
 * closing. Subclasses define only the concurrency model.
 */
public abstract class AbstractScoringEngine implements ConcurrentScoringEngine {

    /** Agencies polled for every request (immutable). */
    protected final List<CreditAgency> agencies;
    private final LongAdder failSafeRejections = new LongAdder();
    private final AtomicBoolean closed = new AtomicBoolean();

    /**
     * Creates the engine.
     *
     * @param agencies agencies to poll for every request (at least one)
     */
    protected AbstractScoringEngine(List<CreditAgency> agencies) {
        if (agencies == null || agencies.isEmpty()) {
            throw new IllegalArgumentException("At least one credit agency is required");
        }
        this.agencies = List.copyOf(agencies);
    }

    @Override
    public final long failSafeRejections() {
        return failSafeRejections.sum();
    }

    @Override
    public final void close() {
        if (closed.compareAndSet(false, true)) {
            releaseResources();
        }
    }

    /** Shuts down the executors owned by the engine. Called at most once. */
    protected abstract void releaseResources();

    /**
     * Builds a fail-safe verdict after an agency failure and records it.
     *
     * @param request     evaluated application
     * @param startNanos  {@link System#nanoTime()} at the beginning of processing
     * @return rejected verdict
     */
    protected final ScoringVerdict failSafe(CreditRequest request, long startNanos) {
        failSafeRejections.increment();
        return ScoringPolicy.failSafeRejection(request, elapsedMillis(startNanos));
    }

    /**
     * Milliseconds elapsed since {@code startNanos}.
     *
     * @param startNanos value of {@link System#nanoTime()} at the start
     * @return elapsed milliseconds
     */
    protected static long elapsedMillis(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }
}
