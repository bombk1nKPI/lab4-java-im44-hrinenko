package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Generates reproducible sets of valid credit applications for the load test.
 */
public final class CreditRequestGenerator {

    private static final long MIN_AMOUNT_KOPECKS =
            CreditRequestValidator.MIN_AMOUNT.movePointRight(2).longValueExact();
    private static final long MAX_AMOUNT_KOPECKS =
            CreditRequestValidator.MAX_AMOUNT.movePointRight(2).longValueExact();

    private CreditRequestGenerator() {
    }

    /**
     * Generates {@code count} valid applications.
     *
     * @param count number of applications
     * @param seed  random seed: the same seed always yields the same list
     * @return immutable list of applications
     */
    public static List<CreditRequest> generate(int count, long seed) {
        if (count < 0) {
            throw new IllegalArgumentException("count must be >= 0, got " + count);
        }
        SplittableRandom random = new SplittableRandom(seed);
        List<CreditRequest> requests = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String taxId = "%010d".formatted(random.nextLong(10_000_000_000L));
            BigDecimal amount = BigDecimal.valueOf(
                            random.nextLong(MIN_AMOUNT_KOPECKS, MAX_AMOUNT_KOPECKS + 1), 2)
                    .setScale(2, RoundingMode.UNNECESSARY);
            int term = random.nextInt(CreditRequestValidator.MIN_TERM_MONTHS,
                    CreditRequestValidator.MAX_TERM_MONTHS + 1);
            requests.add(new CreditRequest(taxId, amount, term));
        }
        return List.copyOf(requests);
    }
}
