package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;

/** Shared test fixtures. */
final class TestData {

    static final CreditRequest VALID_REQUEST =
            new CreditRequest("1234567890", new BigDecimal("50000.00"), 24);

    private TestData() {
    }

    static CreditRequest request(String taxId, String amount, int term) {
        return new CreditRequest(taxId, amount == null ? null : new BigDecimal(amount), term);
    }
}
