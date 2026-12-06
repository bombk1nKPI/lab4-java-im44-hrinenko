package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/**
 * Step 2 of the pipeline for the blocking models: submits one task per agency to the given
 * executor and waits for all responses.
 *
 * <p>Resource safety: if any call fails or the waiting thread is interrupted, all remaining
 * calls are cancelled with interruption, so no task keeps running after the method returns.
 */
final class AgencyFanOut {

    private AgencyFanOut() {
    }

    /**
     * Polls all agencies in parallel.
     *
     * @param executor executor that runs the blocking agency calls
     * @param agencies agencies to poll
     * @param request  validated application
     * @return responses in the order of {@code agencies}
     * @throws BureauUnavailableException if any agency failed after retries
     * @throws CancellationException      if the calling thread was interrupted while waiting
     */
    static List<RiskScore> queryAll(ExecutorService executor, List<CreditAgency> agencies,
                                    CreditRequest request) {
        List<Future<RiskScore>> calls = new ArrayList<>(agencies.size());
        try {
            for (CreditAgency agency : agencies) {
                calls.add(executor.submit(() -> agency.assess(request)));
            }
            List<RiskScore> scores = new ArrayList<>(calls.size());
            for (Future<RiskScore> call : calls) {
                scores.add(call.get());
            }
            return scores;
        } catch (ExecutionException e) {
            cancelAll(calls);
            throw propagate(e.getCause());
        } catch (InterruptedException e) {
            cancelAll(calls);
            Thread.currentThread().interrupt();
            CancellationException cancellation =
                    new CancellationException("Scoring interrupted for taxId " + request.taxId());
            cancellation.initCause(e);
            throw cancellation;
        } catch (RuntimeException e) {
            // e.g. RejectedExecutionException when the engine is being closed
            cancelAll(calls);
            throw e;
        }
    }

    private static void cancelAll(List<Future<RiskScore>> calls) {
        for (Future<RiskScore> call : calls) {
            call.cancel(true);
        }
    }

    private static RuntimeException propagate(Throwable cause) {
        if (cause instanceof RuntimeException runtime) {
            return runtime;
        }
        if (cause instanceof Error error) {
            throw error;
        }
        return new IllegalStateException("Unexpected agency failure", cause);
    }
}
