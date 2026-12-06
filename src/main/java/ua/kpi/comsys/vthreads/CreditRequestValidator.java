package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Step 1 of the pipeline: validation of {@link CreditRequest} against the matrix of
 * allowed values.
 *
 * <table>
 *   <caption>Validation rules</caption>
 *   <tr><th>Field</th><th>Rule</th></tr>
 *   <tr><td>taxId</td><td>exactly 10 digits ({@code \d{10}})</td></tr>
 *   <tr><td>requestedAmount</td><td>{@code [1000.00, 1000000.00]} UAH</td></tr>
 *   <tr><td>termMonths</td><td>{@code [1, 120]}</td></tr>
 * </table>
 */
public final class CreditRequestValidator {

    /** Ukrainian individual tax number: exactly 10 ASCII digits. */
    private static final Pattern TAX_ID_PATTERN = Pattern.compile("\\d{10}");

    /** Minimum requested amount, UAH (inclusive). */
    public static final BigDecimal MIN_AMOUNT = new BigDecimal("1000.00");
    /** Maximum requested amount, UAH (inclusive). */
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000.00");
    /** Minimum credit term, months (inclusive). */
    public static final int MIN_TERM_MONTHS = 1;
    /** Maximum credit term, months (inclusive). */
    public static final int MAX_TERM_MONTHS = 120;

    private CreditRequestValidator() {
    }

    /**
     * Validates the application.
     *
     * @param request application to check
     * @throws IllegalArgumentException describing the first violated rule
     */
    public static void validate(CreditRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("CreditRequest must not be null");
        }
        validateTaxId(request.taxId());
        validateAmount(request.requestedAmount());
        validateTerm(request.termMonths());
    }

    private static void validateTaxId(String taxId) {
        if (taxId == null || !TAX_ID_PATTERN.matcher(taxId).matches()) {
            throw new IllegalArgumentException(
                    "taxId must consist of exactly 10 digits, got: " + taxId);
        }
    }

    private static void validateAmount(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("requestedAmount must not be null");
        }
        if (amount.compareTo(MIN_AMOUNT) < 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException(
                    "requestedAmount must be in [%s, %s] UAH, got: %s"
                            .formatted(MIN_AMOUNT, MAX_AMOUNT, amount.toPlainString()));
        }
    }

    private static void validateTerm(int termMonths) {
        if (termMonths < MIN_TERM_MONTHS || termMonths > MAX_TERM_MONTHS) {
            throw new IllegalArgumentException(
                    "termMonths must be in [%d, %d], got: %d"
                            .formatted(MIN_TERM_MONTHS, MAX_TERM_MONTHS, termMonths));
        }
    }
}
