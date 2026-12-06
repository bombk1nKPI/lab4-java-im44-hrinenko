package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CreditRequestValidatorTest {

    @Test
    @DisplayName("valid request passes validation")
    void acceptsValidRequest() {
        assertDoesNotThrow(() -> CreditRequestValidator.validate(TestData.VALID_REQUEST));
    }

    @Test
    void rejectsNullRequest() {
        assertThrows(IllegalArgumentException.class, () -> CreditRequestValidator.validate(null));
    }

    @ParameterizedTest(name = "taxId = [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {"123456789", "12345678901", "12345abcde", " 1234567890",
            "1234567890 ", "12-3456789", "１２３４５６７８９０"})
    void rejectsMalformedTaxId(String taxId) {
        var request = TestData.request(taxId, "50000.00", 12);
        var error = assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(request));
        assertTrue(error.getMessage().contains("taxId"));
    }

    @ParameterizedTest(name = "amount = {0}")
    @ValueSource(strings = {"999.99", "0", "-5000", "1000000.01", "5000000"})
    void rejectsAmountOutOfRange(String amount) {
        var request = TestData.request("1234567890", amount, 12);
        var error = assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(request));
        assertTrue(error.getMessage().contains("requestedAmount"));
    }

    @Test
    void rejectsNullAmount() {
        var request = TestData.request("1234567890", null, 12);
        assertThrows(IllegalArgumentException.class, () -> CreditRequestValidator.validate(request));
    }

    @ParameterizedTest(name = "term = {0}")
    @ValueSource(ints = {0, -1, 121, Integer.MAX_VALUE, Integer.MIN_VALUE})
    void rejectsTermOutOfRange(int term) {
        var request = TestData.request("1234567890", "50000.00", term);
        var error = assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(request));
        assertTrue(error.getMessage().contains("termMonths"));
    }

    @ParameterizedTest(name = "amount = {0}, term = {1}")
    @CsvSource({"1000.00, 1", "1000000.00, 120", "1000, 60", "999999.999, 119"})
    @DisplayName("boundary values are inclusive")
    void acceptsBoundaries(String amount, int term) {
        var request = TestData.request("0000000000", amount, term);
        assertDoesNotThrow(() -> CreditRequestValidator.validate(request));
    }
}
