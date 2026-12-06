package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * <b>Model 1: classic platform threads.</b>
 *
 * <p>Requests are handled by a fixed {@link ThreadPoolExecutor} of {@code poolSize} OS threads
 * (10 by default), so at most {@code poolSize} applications are processed at the same time
 * and the rest wait in the queue. Each handler fans the agency calls out to a separate I/O
 * pool of {@code poolSize * agencies} OS threads and blocks until all responses arrive.
 *
 * <p>The two pools are separated on purpose: if handlers submitted their nested agency calls
 * to the same bounded pool, all threads could end up waiting for tasks that never get a
 * thread (thread-starvation deadlock).
 */
public final class ThreadPoolScoringEngine extends AbstractScoringEngine {

    /** Default number of request-handling platform threads. */
    public static final int DEFAULT_POOL_SIZE = 10;

    private final int poolSize;
    private final ThreadPoolExecutor requestPool;
    private final ThreadPoolExecutor ioPool;

    /**
     * Creates the engine with {@value #DEFAULT_POOL_SIZE} request-handling threads.
     *
     * @param agencies agencies to poll
     */
    public ThreadPoolScoringEngine(List<CreditAgency> agencies) {
        this(agencies, DEFAULT_POOL_SIZE);
    }

    /**
     * Creates the engine.
     *
     * @param agencies agencies to poll
     * @param poolSize number of request-handling platform threads
     */
    public ThreadPoolScoringEngine(List<CreditAgency> agencies, int poolSize) {
        super(agencies);
        this.poolSize = poolSize;
        this.requestPool = ExecutorSupport.fixedPlatformPool("tp-request-", poolSize);
        this.ioPool = ExecutorSupport.fixedPlatformPool("tp-io-", poolSize * this.agencies.size());
    }

    @Override
    public String approachName() {
        return "ThreadPoolExecutor (" + poolSize + " platform threads)";
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        CreditRequestValidator.validate(request);
        long start = System.nanoTime();
        try {
            List<RiskScore> scores = AgencyFanOut.queryAll(ioPool, agencies, request);
            return ScoringPolicy.decide(request, scores, elapsedMillis(start));
        } catch (BureauUnavailableException e) {
            return failSafe(request, start);
        }
    }

    @Override
    public CompletableFuture<ScoringVerdict> submit(CreditRequest request) {
        return ExecutorSupport.completionHandle(requestPool, () -> evaluateRequest(request));
    }

    @Override
    protected void releaseResources() {
        ExecutorSupport.shutdownGracefully(requestPool);
        ExecutorSupport.shutdownGracefully(ioPool);
    }
}
