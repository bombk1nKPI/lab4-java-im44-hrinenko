package ua.kpi.comsys.vthreads;

import java.time.Duration;

/**
 * Behaviour of simulated rating agencies.
 *
 * @param minLatency    lower bound of a successful call's latency
 * @param maxLatency    upper bound of a successful call's latency
 * @param failureRate   probability {@code [0, 1]} that a single call fails with an I/O error
 * @param blacklistRate probability {@code [0, 1]} that the agency blacklists a borrower
 * @param readTimeout   client read timeout: a "hung" call fails after this time
 */
public record SimulationSettings(
        Duration minLatency,
        Duration maxLatency,
        double failureRate,
        double blacklistRate,
        Duration readTimeout
) {

    /** Assignment parameters: 300-700 ms latency, 1% I/O failures, 2% blacklisting. */
    public static final SimulationSettings SPECIFICATION = new SimulationSettings(
            Duration.ofMillis(300), Duration.ofMillis(700), 0.01, 0.02, Duration.ofMillis(1000));

    /**
     * Validates the settings.
     *
     * @throws IllegalArgumentException if any value is out of range
     */
    public SimulationSettings {
        requireNonNegative(minLatency, "minLatency");
        requireNonNegative(maxLatency, "maxLatency");
        requireNonNegative(readTimeout, "readTimeout");
        if (minLatency.compareTo(maxLatency) > 0) {
            throw new IllegalArgumentException("minLatency must not exceed maxLatency");
        }
        requireProbability(failureRate, "failureRate");
        requireProbability(blacklistRate, "blacklistRate");
    }

    /**
     * Settings without failures and blacklisting, with fixed latency. Handy for tests.
     *
     * @param latency fixed latency of each call
     * @return deterministic settings
     */
    public static SimulationSettings reliable(Duration latency) {
        return new SimulationSettings(latency, latency, 0.0, 0.0, Duration.ofSeconds(1));
    }

    private static void requireNonNegative(Duration value, String name) {
        if (value == null || value.isNegative()) {
            throw new IllegalArgumentException(name + " must be a non-negative duration");
        }
    }

    private static void requireProbability(double value, String name) {
        if (!(value >= 0.0 && value <= 1.0)) {
            throw new IllegalArgumentException(name + " must be in [0, 1], got " + value);
        }
    }
}
