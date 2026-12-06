package ua.kpi.comsys.vthreads;

/**
 * Final decision on a credit application.
 *
 * @param traceId          unique identifier in the form {@code TRACE-FIN-<UUID>}
 * @param request          the evaluated application
 * @param finalScore       arithmetic mean of agency scores, or {@code 0} if a stop factor fired
 * @param approved         {@code true} if the credit is approved
 * @param processingTimeMs time spent inside the scoring engine, in milliseconds
 */
public record ScoringVerdict(
        String traceId,
        CreditRequest request,
        int finalScore,
        boolean approved,
        long processingTimeMs
) {
}
