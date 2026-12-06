package ua.kpi.comsys.vthreads;

import java.util.Arrays;

/**
 * Latency distribution of one benchmark phase, in milliseconds.
 *
 * @param count  number of samples
 * @param min    fastest request
 * @param mean   arithmetic mean
 * @param p50    median
 * @param p95    95th percentile
 * @param p99    99th percentile
 * @param max    slowest request
 */
public record LatencyStats(int count, double min, double mean, double p50, double p95,
                           double p99, double max) {

    private static final double NANOS_PER_MILLI = 1_000_000.0;

    /**
     * Computes the distribution using the nearest-rank percentile definition.
     *
     * @param latenciesNanos latencies in nanoseconds (the array is not modified)
     * @return statistics in milliseconds
     */
    public static LatencyStats fromNanos(long[] latenciesNanos) {
        if (latenciesNanos == null || latenciesNanos.length == 0) {
            throw new IllegalArgumentException("At least one latency sample is required");
        }
        long[] sorted = latenciesNanos.clone();
        Arrays.sort(sorted);
        double mean = Arrays.stream(sorted).average().orElseThrow();
        return new LatencyStats(
                sorted.length,
                toMillis(sorted[0]),
                mean / NANOS_PER_MILLI,
                toMillis(percentile(sorted, 50)),
                toMillis(percentile(sorted, 95)),
                toMillis(percentile(sorted, 99)),
                toMillis(sorted[sorted.length - 1]));
    }

    /**
     * Nearest-rank percentile: the smallest value such that at least {@code p}% of samples
     * are less than or equal to it.
     *
     * @param sorted     ascending samples
     * @param percentile percentile in {@code (0, 100]}
     * @return sample value
     */
    static long percentile(long[] sorted, double percentile) {
        if (percentile <= 0 || percentile > 100) {
            throw new IllegalArgumentException("percentile must be in (0, 100]");
        }
        int rank = (int) Math.ceil(percentile / 100.0 * sorted.length);
        return sorted[Math.max(rank, 1) - 1];
    }

    private static double toMillis(long nanos) {
        return nanos / NANOS_PER_MILLI;
    }
}
