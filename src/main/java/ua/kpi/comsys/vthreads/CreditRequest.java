package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;

/**
 * Borrower's credit application.
 *
 * <p>The record is deliberately a plain data carrier: validation is the first step of the
 * scoring pipeline and is performed by {@link CreditRequestValidator} inside every
 * {@link FinancialScoringEngine} implementation.
 *
 * @param taxId           Ukrainian individual tax number (10 digits)
 * @param requestedAmount requested amount in UAH, {@code [1000.00, 1000000.00]}
 * @param termMonths      credit term in months, {@code [1, 120]}
 */
public record CreditRequest(
        String taxId,
        BigDecimal requestedAmount,
        int termMonths
) {
}
