package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * <b>Model 2: asynchronous CompletableFuture pipeline.</b>
 *
 * <p>The caller never blocks: every agency call becomes a
 * {@link CompletableFuture#supplyAsync(java.util.function.Supplier, java.util.concurrent.Executor)}
 * stage, the results are combined with {@link CompletableFuture#allOf(CompletableFuture[])},
 * and the verdict is produced by follow-up stages.
 *
 * <p>The agency client itself is still blocking, so each in-flight call occupies a platform
 * thread of a dedicated I/O pool ({@code poolSize} threads). The common
 * {@code ForkJoinPool} is deliberately not used: it is sized for CPU-bound work
 * (cores - 1 threads) and blocking calls would starve the rest of the JVM.
 */
public final class CompletableFutureScoringEngine extends AbstractScoringEngine {

    /** Default size of the I/O pool that runs blocking agency calls. */
    public static final int DEFAULT_POOL_SIZE = 200;

    private final int poolSize;
    private final ThreadPoolExecutor ioPool;

    /**
     * Creates the engine with a {@value #DEFAULT_POOL_SIZE}-thread I/O pool.
     *
     * @param agencies agencies to poll
     */
    public CompletableFutureScoringEngine(List<CreditAgency> agencies) {
        this(agencies, DEFAULT_POOL_SIZE);
    }

    /**
     * Creates the engine.
     *
     * @param agencies agencies to poll
     * @param poolSize number of platform threads that run agency calls
     */
    public CompletableFutureScoringEngine(List<CreditAgency> agencies, int poolSize) {
        super(agencies);
        this.poolSize = poolSize;
        this.ioPool = ExecutorSupport.fixedPlatformPool("cf-io-", poolSize);
    }

    @Override
    public String approachName() {
        return "CompletableFuture (" + poolSize + "-thread I/O pool)";
    }

    /**
     * Synchronous facade over {@link #submit(CreditRequest)}.
     */
    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        try {
            return submit(request).join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            if (e.getCause() instanceof Error error) {
                throw error;
            }
            throw e;
        }
    }

    @Override
    public CompletableFuture<ScoringVerdict> submit(CreditRequest request) {
        try {
            CreditRequestValidator.validate(request);
        } catch (IllegalArgumentException invalid) {
            return CompletableFuture.failedFuture(invalid);
        }
        long start = System.nanoTime();
        try {
            List<CompletableFuture<RiskScore>> calls = agencies.stream()
                    .map(agency -> CompletableFuture.supplyAsync(
                            () -> agency.assess(request), ioPool))
                    .toList();
            return CompletableFuture.allOf(calls.toArray(new CompletableFuture<?>[0]))
                    .thenApply(ignored -> calls.stream().map(CompletableFuture::join).toList())
                    .thenApply(scores -> ScoringPolicy.decide(request, scores, elapsedMillis(start)))
                    .exceptionally(failure -> recover(request, start, failure));
        } catch (RuntimeException rejected) {
            // RejectedExecutionException when the engine is already closed
            return CompletableFuture.failedFuture(rejected);
        }
    }

    private ScoringVerdict recover(CreditRequest request, long start, Throwable failure) {
        Throwable cause = failure instanceof CompletionException && failure.getCause() != null
                ? failure.getCause()
                : failure;
        if (cause instanceof BureauUnavailableException) {
            return failSafe(request, start);
        }
        throw failure instanceof CompletionException completion
                ? completion
                : new CompletionException(failure);
    }

    @Override
    protected void releaseResources() {
        ExecutorSupport.shutdownGracefully(ioPool);
    }
}
