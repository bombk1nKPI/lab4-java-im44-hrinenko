package ua.kpi.comsys.vthreads;

/**
 * Response of a single rating agency.
 *
 * @param agencyName    name of the agency that produced the score
 * @param score         credit rating in the range {@code [300, 850]}
 * @param isBlacklisted {@code true} if the borrower is on the agency's stop list
 */
public record RiskScore(
        String agencyName,
        int score,
        boolean isBlacklisted
) {

    /** Lowest possible credit rating. */
    public static final int MIN_SCORE = 300;

    /** Highest possible credit rating. */
    public static final int MAX_SCORE = 850;

    /**
     * Guards against malformed agency responses.
     *
     * @throws IllegalArgumentException if the agency name is blank or the score is out of range
     */
    public RiskScore {
        if (agencyName == null || agencyName.isBlank()) {
            throw new IllegalArgumentException("agencyName must not be blank");
        }
        if (score < MIN_SCORE || score > MAX_SCORE) {
            throw new IllegalArgumentException(
                    "score must be in [%d, %d], got %d".formatted(MIN_SCORE, MAX_SCORE, score));
        }
    }
}
