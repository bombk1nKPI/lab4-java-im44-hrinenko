package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * <b>Model 3: virtual threads.</b>
 *
 * <p>Every request gets its own virtual thread ({@link Executors#newVirtualThreadPerTaskExecutor()}),
 * and inside it every agency call gets another virtual thread. The code is written in the
 * simple blocking style, but a blocked virtual thread releases its carrier (an OS thread of
 * the JVM scheduler), so tens of thousands of concurrent blocking calls are served by a
 * handful of platform threads.
 *
 * <p>Resource safety:
 * <ul>
 *   <li>the per-request executor lives in try-with-resources: {@code close()} waits for all
 *       agency calls of that request, so no virtual thread outlives the request;</li>
 *   <li>on failure the remaining calls are cancelled by {@link AgencyFanOut};</li>
 *   <li>the engine-level executor is shut down in {@link #close()} with a bounded wait.</li>
 * </ul>
 */
public final class VirtualThreadScoringEngine extends AbstractScoringEngine {

    private final ExecutorService requestExecutor = Executors.newVirtualThreadPerTaskExecutor();

    /**
     * Creates the engine.
     *
     * @param agencies agencies to poll
     */
    public VirtualThreadScoringEngine(List<CreditAgency> agencies) {
        super(agencies);
    }

    @Override
    public String approachName() {
        return "Virtual Threads (thread per task)";
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        CreditRequestValidator.validate(request);
        long start = System.nanoTime();
        try (ExecutorService perRequest = Executors.newVirtualThreadPerTaskExecutor()) {
            List<RiskScore> scores = AgencyFanOut.queryAll(perRequest, agencies, request);
            return ScoringPolicy.decide(request, scores, elapsedMillis(start));
        } catch (BureauUnavailableException e) {
            return failSafe(request, start);
        }
    }

    @Override
    public CompletableFuture<ScoringVerdict> submit(CreditRequest request) {
        return ExecutorSupport.completionHandle(requestExecutor, () -> evaluateRequest(request));
    }

    @Override
    protected void releaseResources() {
        ExecutorSupport.shutdownGracefully(requestExecutor);
    }
}
