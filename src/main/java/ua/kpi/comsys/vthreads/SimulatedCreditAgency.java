package ua.kpi.comsys.vthreads;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Objects;
import java.util.SplittableRandom;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Simulated remote rating agency with blocking network latency.
 *
 * <ul>
 *   <li>a successful call blocks the thread for a random time within
 *       {@code [minLatency, maxLatency]} ({@link Thread#sleep(Duration)} plays the role of
 *       waiting for the socket);</li>
 *   <li>with probability {@code failureRate} the call fails: half of the failures are fast
 *       connection errors ({@link ConnectException}), the other half are read timeouts
 *       ({@link SocketTimeoutException}) after {@code readTimeout};</li>
 *   <li>the score and blacklist flag are <b>deterministic</b> for a given
 *       ({@code taxId}, agency) pair, so every execution model produces the same decisions
 *       for the same input and benchmark results can be cross-checked.</li>
 * </ul>
 *
 * <p>The class is stateless and thread-safe.
 */
public final class SimulatedCreditAgency implements CreditAgency {

    private static final Duration CONNECT_FAILURE_DELAY = Duration.ofMillis(20);

    private final String name;
    private final SimulationSettings settings;

    /**
     * Creates a simulated agency.
     *
     * @param name     agency name
     * @param settings latency and failure profile
     */
    public SimulatedCreditAgency(String name, SimulationSettings settings) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Agency name must not be blank");
        }
        this.name = name;
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public RiskScore assess(CreditRequest request) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (settings.failureRate() > 0 && random.nextDouble() < settings.failureRate()) {
            simulateFailure(random.nextBoolean());
        }
        block(randomLatency(random));
        return scoreFor(request.taxId());
    }

    private void simulateFailure(boolean connectionError) {
        if (connectionError) {
            block(CONNECT_FAILURE_DELAY);
            throw new BureauUnavailableException(name, "connection failed",
                    new ConnectException("Connection refused"));
        }
        block(settings.readTimeout());
        throw new BureauUnavailableException(name, "read timeout",
                new SocketTimeoutException("Read timed out after "
                        + settings.readTimeout().toMillis() + " ms"));
    }

    private Duration randomLatency(ThreadLocalRandom random) {
        long min = settings.minLatency().toNanos();
        long max = settings.maxLatency().toNanos();
        return Duration.ofNanos(min == max ? min : random.nextLong(min, max + 1));
    }

    /** Deterministic score derived from the tax id and the agency name. */
    private RiskScore scoreFor(String taxId) {
        long seed = ((long) taxId.hashCode() << 32) ^ name.hashCode();
        SplittableRandom profile = new SplittableRandom(seed);
        int score = profile.nextInt(RiskScore.MIN_SCORE, RiskScore.MAX_SCORE + 1);
        boolean blacklisted = profile.nextDouble() < settings.blacklistRate();
        return new RiskScore(name, score, blacklisted);
    }

    private void block(Duration duration) {
        if (duration.isZero()) {
            return;
        }
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BureauUnavailableException(name, "call interrupted", e);
        }
    }
}
