package ua.kpi.comsys.vthreads;

import java.util.List;

/**
 * Factory of the three rating agencies polled by the scoring service.
 */
public final class CreditAgencies {

    /** Credit history bureau. */
    public static final String CREDIT_HISTORY = "Bureau CreditHistory";
    /** Bank's internal scoring model. */
    public static final String BANK_INTERNAL_SCORING = "BankInternalScoring";
    /** Registry of blacklisted borrowers. */
    public static final String BLACKLIST_REGISTRY = "BlacklistRegistry";

    /** One retry after the first failure. */
    public static final int DEFAULT_MAX_ATTEMPTS = 2;

    private CreditAgencies() {
    }

    /**
     * Creates the three simulated agencies wrapped with retries.
     *
     * @param settings    latency and failure profile
     * @param maxAttempts attempts per call (including the first one)
     * @return immutable list of agencies
     */
    public static List<CreditAgency> simulated(SimulationSettings settings, int maxAttempts) {
        return List.of(CREDIT_HISTORY, BANK_INTERNAL_SCORING, BLACKLIST_REGISTRY).stream()
                .map(name -> (CreditAgency) new RetryingCreditAgency(
                        new SimulatedCreditAgency(name, settings), maxAttempts))
                .toList();
    }
}
