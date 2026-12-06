package ua.kpi.comsys.vthreads;

/**
 * Borrower scoring service: validates the application, polls rating agencies in parallel
 * and produces the final verdict.
 */
public interface FinancialScoringEngine {

    /**
     * Evaluates a credit application synchronously.
     *
     * @param request credit application
     * @return final verdict; if agencies are unavailable the verdict is a fail-safe rejection
     * @throws IllegalArgumentException if the application violates the validation rules
     */
    ScoringVerdict evaluateRequest(CreditRequest request);
}
