package ua.kpi.comsys.vthreads;

import java.util.Objects;

/**
 * Decorator that retries transient agency failures.
 *
 * <p>A call is retried only on {@link BureauUnavailableException}. Interrupted calls are
 * never retried: interruption means the caller cancelled the operation.
 */
public final class RetryingCreditAgency implements CreditAgency {

    private final CreditAgency delegate;
    private final int maxAttempts;

    /**
     * Creates the decorator.
     *
     * @param delegate    agency to call
     * @param maxAttempts total number of attempts (1 means no retries)
     */
    public RetryingCreditAgency(CreditAgency delegate, int maxAttempts) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1, got " + maxAttempts);
        }
        this.maxAttempts = maxAttempts;
    }

    @Override
    public String name() {
        return delegate.name();
    }

    @Override
    public RiskScore assess(CreditRequest request) {
        BureauUnavailableException lastFailure = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return delegate.assess(request);
            } catch (BureauUnavailableException e) {
                if (lastFailure != null) {
                    e.addSuppressed(lastFailure);
                }
                lastFailure = e;
                if (Thread.currentThread().isInterrupted()) {
                    break;
                }
            }
        }
        throw lastFailure;
    }
}
