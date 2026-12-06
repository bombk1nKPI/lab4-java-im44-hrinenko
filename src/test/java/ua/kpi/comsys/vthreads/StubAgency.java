package ua.kpi.comsys.vthreads;

import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Configurable test double of {@link CreditAgency} that records how it was called.
 */
final class StubAgency implements CreditAgency {

    private final String name;
    private final int score;
    private final boolean blacklisted;
    private final Duration delay;
    private final AtomicInteger failuresLeft;

    final AtomicInteger calls = new AtomicInteger();
    final AtomicInteger inFlight = new AtomicInteger();
    final AtomicInteger maxInFlight = new AtomicInteger();
    final Set<Boolean> virtualThreadFlags = ConcurrentHashMap.newKeySet();
    final Set<String> threadNames = ConcurrentHashMap.newKeySet();

    private StubAgency(String name, int score, boolean blacklisted, Duration delay, int failures) {
        this.name = name;
        this.score = score;
        this.blacklisted = blacklisted;
        this.delay = delay;
        this.failuresLeft = new AtomicInteger(failures);
    }

    static StubAgency scoring(String name, int score) {
        return new StubAgency(name, score, false, Duration.ZERO, 0);
    }

    static StubAgency blacklisting(String name, int score) {
        return new StubAgency(name, score, true, Duration.ZERO, 0);
    }

    static StubAgency slow(String name, int score, Duration delay) {
        return new StubAgency(name, score, false, delay, 0);
    }

    /** Fails the first {@code failures} calls with an I/O error, then succeeds. */
    static StubAgency flaky(String name, int score, int failures) {
        return new StubAgency(name, score, false, Duration.ZERO, failures);
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public RiskScore assess(CreditRequest request) {
        calls.incrementAndGet();
        maxInFlight.accumulateAndGet(inFlight.incrementAndGet(), Math::max);
        virtualThreadFlags.add(Thread.currentThread().isVirtual());
        threadNames.add(Thread.currentThread().getName());
        try {
            if (!delay.isZero()) {
                Thread.sleep(delay);
            }
            if (failuresLeft.getAndDecrement() > 0) {
                throw new BureauUnavailableException(name, "simulated outage",
                        new IOException("Connection reset"));
            }
            return new RiskScore(name, score, blacklisted);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BureauUnavailableException(name, "interrupted", e);
        } finally {
            inFlight.decrementAndGet();
        }
    }
}
