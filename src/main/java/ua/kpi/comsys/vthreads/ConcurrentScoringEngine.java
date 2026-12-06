package ua.kpi.comsys.vthreads;

import java.util.concurrent.CompletableFuture;

/**
 * Scoring engine that owns its execution resources (thread pools) and can accept requests
 * concurrently. Every implementation represents one concurrency model under comparison.
 *
 * <p>Implementations must be closed after use to release threads; {@link #close()} is
 * idempotent and never hangs indefinitely.
 */
public interface ConcurrentScoringEngine extends FinancialScoringEngine, AutoCloseable {

    /**
     * Human-readable name of the concurrency model, used in benchmark reports.
     *
     * @return approach name
     */
    String approachName();

    /**
     * Accepts a request for asynchronous processing using the engine's own request-handling
     * model (platform thread pool, CompletableFuture pipeline or a virtual thread per request).
     *
     * @param request credit application
     * @return future completed with the verdict, or exceptionally with
     *         {@link IllegalArgumentException} for invalid input
     */
    CompletableFuture<ScoringVerdict> submit(CreditRequest request);

    /**
     * Number of fail-safe rejections caused by agencies that stayed unavailable after retries.
     *
     * @return fail-safe rejection count since the engine was created
     */
    long failSafeRejections();

    /** Stops accepting requests, waits for running ones and releases all threads. */
    @Override
    void close();
}
