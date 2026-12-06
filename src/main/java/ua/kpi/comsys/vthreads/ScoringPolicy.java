package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.UUID;

/**
 * Steps 3 and 4 of the pipeline: final score calculation, stop-factor check and verdict
 * construction. Pure business logic shared by all three execution models.
 */
public final class ScoringPolicy {

    /** Minimum final score required for approval. */
    public static final int APPROVAL_THRESHOLD = 650;

    /** Prefix of every verdict trace identifier. */
    public static final String TRACE_PREFIX = "TRACE-FIN-";

    private ScoringPolicy() {
    }

    /**
     * Builds the verdict from agency responses.
     *
     * <ul>
     *   <li>{@code finalScore = (score1 + score2 + ... + scoreN) / N} (integer division);</li>
     *   <li>if at least one agency reports {@code isBlacklisted == true}, the application is
     *       rejected and {@code finalScore} is reset to {@code 0};</li>
     *   <li>otherwise the application is approved when {@code finalScore >= 650}.</li>
     * </ul>
     *
     * @param request          evaluated application
     * @param scores           responses of all polled agencies (must not be empty)
     * @param processingTimeMs measured processing time
     * @return the verdict
     */
    public static ScoringVerdict decide(CreditRequest request, List<RiskScore> scores,
                                        long processingTimeMs) {
        if (scores == null || scores.isEmpty()) {
            throw new IllegalArgumentException("At least one agency score is required");
        }
        boolean blacklisted = scores.stream().anyMatch(RiskScore::isBlacklisted);
        if (blacklisted) {
            return new ScoringVerdict(newTraceId(), request, 0, false, processingTimeMs);
        }
        int sum = scores.stream().mapToInt(RiskScore::score).sum();
        int finalScore = sum / scores.size();
        boolean approved = finalScore >= APPROVAL_THRESHOLD;
        return new ScoringVerdict(newTraceId(), request, finalScore, approved, processingTimeMs);
    }

    /**
     * Fail-safe verdict used when at least one agency stayed unavailable after retries.
     * A credit decision without a complete stop-list check is never approved.
     *
     * @param request          evaluated application
     * @param processingTimeMs measured processing time
     * @return rejected verdict with {@code finalScore == 0}
     */
    public static ScoringVerdict failSafeRejection(CreditRequest request, long processingTimeMs) {
        return new ScoringVerdict(newTraceId(), request, 0, false, processingTimeMs);
    }

    /**
     * Generates a trace identifier in the form {@code TRACE-FIN-<UUID>}.
     *
     * @return new trace identifier
     */
    public static String newTraceId() {
        return TRACE_PREFIX + UUID.randomUUID();
    }
}
