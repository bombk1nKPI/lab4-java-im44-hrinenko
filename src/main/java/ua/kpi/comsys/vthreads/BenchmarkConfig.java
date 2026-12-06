package ua.kpi.comsys.vthreads;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Benchmark parameters. Defaults reproduce the assignment specification; every value can be
 * overridden from the command line with {@code --key=value}.
 *
 * @param requests        requests in the measured execution phase
 * @param warmupRequests  requests in the JIT warm-up phase
 * @param minDelayMs      minimum agency latency
 * @param maxDelayMs      maximum agency latency
 * @param poolSize        request threads of the ThreadPoolExecutor model
 * @param cfPoolSize      I/O threads of the CompletableFuture model
 * @param failureRate     probability of an I/O failure per agency call
 * @param blacklistRate   probability that an agency blacklists a borrower
 * @param readTimeoutMs   read timeout of a "hung" agency call
 * @param maxAttempts     attempts per agency call (1 = no retries)
 * @param approaches      approaches to run, in order
 * @param seed            seed of the request generator
 * @param phaseTimeout    upper bound for one phase; protects the benchmark from hanging
 * @param reportFile      optional Markdown report path, {@code null} to skip
 * @param help            print usage and exit
 */
public record BenchmarkConfig(
        int requests,
        int warmupRequests,
        long minDelayMs,
        long maxDelayMs,
        int poolSize,
        int cfPoolSize,
        double failureRate,
        double blacklistRate,
        long readTimeoutMs,
        int maxAttempts,
        List<ScoringApproach> approaches,
        long seed,
        Duration phaseTimeout,
        Path reportFile,
        boolean help
) {

    /** Configuration from the assignment: 10 000 requests, 1 000 warm-up, 300-700 ms. */
    public static final BenchmarkConfig DEFAULT = new BenchmarkConfig(
            10_000, 1_000, 300, 700,
            ThreadPoolScoringEngine.DEFAULT_POOL_SIZE,
            CompletableFutureScoringEngine.DEFAULT_POOL_SIZE,
            0.01, 0.02, 1_000, CreditAgencies.DEFAULT_MAX_ATTEMPTS,
            List.of(ScoringApproach.values()), 42L, Duration.ofHours(1), null, false);

    /**
     * Validates the configuration.
     *
     * @throws IllegalArgumentException for out-of-range values
     */
    public BenchmarkConfig {
        requireAtLeast(requests, 1, "requests");
        requireAtLeast(warmupRequests, 0, "warmup");
        requireAtLeast(minDelayMs, 0, "min-delay");
        requireAtLeast(maxDelayMs, minDelayMs, "max-delay (must be >= min-delay)");
        requireAtLeast(poolSize, 1, "pool-size");
        requireAtLeast(cfPoolSize, 1, "cf-pool-size");
        requireAtLeast(readTimeoutMs, 0, "read-timeout");
        requireAtLeast(maxAttempts, 1, "max-attempts");
        if (approaches == null || approaches.isEmpty()) {
            throw new IllegalArgumentException("At least one approach is required");
        }
        approaches = List.copyOf(approaches);
        if (phaseTimeout == null || phaseTimeout.isNegative() || phaseTimeout.isZero()) {
            throw new IllegalArgumentException("phase-timeout must be positive");
        }
        // probabilities are validated by SimulationSettings
        simulation(failureRate, blacklistRate, minDelayMs, maxDelayMs, readTimeoutMs);
    }

    /**
     * Agency simulation settings derived from this configuration.
     *
     * @return simulation settings
     */
    public SimulationSettings simulationSettings() {
        return simulation(failureRate, blacklistRate, minDelayMs, maxDelayMs, readTimeoutMs);
    }

    /**
     * Parses command-line arguments of the form {@code --key=value}.
     *
     * @param args command-line arguments
     * @return configuration (defaults for missing keys)
     * @throws IllegalArgumentException for unknown keys or malformed values
     */
    public static BenchmarkConfig parse(String... args) {
        Builder builder = new Builder(DEFAULT);
        for (String arg : args) {
            if (arg.equals("--help") || arg.equals("-h")) {
                builder.help = true;
                continue;
            }
            if (!arg.startsWith("--") || !arg.contains("=")) {
                throw new IllegalArgumentException("Expected --key=value, got: " + arg);
            }
            String key = arg.substring(2, arg.indexOf('='));
            String value = arg.substring(arg.indexOf('=') + 1).trim();
            builder.set(key, value);
        }
        return builder.build();
    }

    /**
     * Command-line help.
     *
     * @return usage text
     */
    public static String usage() {
        return """
                Usage: ./gradlew run --args="[options]"

                Options (defaults follow the assignment specification):
                  --requests=N          requests in the execution phase        (default 10000)
                  --warmup=N            requests in the warm-up phase          (default 1000)
                  --min-delay=MS        minimum agency latency, ms             (default 300)
                  --max-delay=MS        maximum agency latency, ms             (default 700)
                  --pool-size=N         ThreadPoolExecutor request threads     (default 10)
                  --cf-pool-size=N      CompletableFuture I/O threads          (default 200)
                  --failure-rate=P      I/O failure probability per call       (default 0.01)
                  --blacklist-rate=P    blacklist probability per agency       (default 0.02)
                  --read-timeout=MS     timeout of a hung agency call, ms      (default 1000)
                  --max-attempts=N      attempts per agency call               (default 2)
                  --approaches=LIST     comma-separated: threadpool,cf,virtual (default all)
                  --seed=N              request generator seed                 (default 42)
                  --phase-timeout=SEC   max duration of one phase, seconds     (default 3600)
                  --report=PATH         also write a Markdown report to PATH
                  --help                show this help

                Example (10x faster run):
                  ./gradlew run --args="--min-delay=30 --max-delay=70"
                """;
    }

    private static SimulationSettings simulation(double failureRate, double blacklistRate,
                                                 long minDelayMs, long maxDelayMs,
                                                 long readTimeoutMs) {
        return new SimulationSettings(Duration.ofMillis(minDelayMs), Duration.ofMillis(maxDelayMs),
                failureRate, blacklistRate, Duration.ofMillis(readTimeoutMs));
    }

    private static void requireAtLeast(long value, long min, String name) {
        if (value < min) {
            throw new IllegalArgumentException(name + " must be >= " + min + ", got " + value);
        }
    }

    /** Mutable accumulator used while parsing. */
    private static final class Builder {
        private int requests;
        private int warmupRequests;
        private long minDelayMs;
        private long maxDelayMs;
        private int poolSize;
        private int cfPoolSize;
        private double failureRate;
        private double blacklistRate;
        private long readTimeoutMs;
        private int maxAttempts;
        private List<ScoringApproach> approaches;
        private long seed;
        private Duration phaseTimeout;
        private Path reportFile;
        private boolean help;

        private Builder(BenchmarkConfig defaults) {
            requests = defaults.requests();
            warmupRequests = defaults.warmupRequests();
            minDelayMs = defaults.minDelayMs();
            maxDelayMs = defaults.maxDelayMs();
            poolSize = defaults.poolSize();
            cfPoolSize = defaults.cfPoolSize();
            failureRate = defaults.failureRate();
            blacklistRate = defaults.blacklistRate();
            readTimeoutMs = defaults.readTimeoutMs();
            maxAttempts = defaults.maxAttempts();
            approaches = defaults.approaches();
            seed = defaults.seed();
            phaseTimeout = defaults.phaseTimeout();
            reportFile = defaults.reportFile();
            help = defaults.help();
        }

        private void set(String key, String value) {
            try {
                switch (key) {
                    case "requests" -> requests = Integer.parseInt(value);
                    case "warmup" -> warmupRequests = Integer.parseInt(value);
                    case "min-delay" -> minDelayMs = Long.parseLong(value);
                    case "max-delay" -> maxDelayMs = Long.parseLong(value);
                    case "pool-size" -> poolSize = Integer.parseInt(value);
                    case "cf-pool-size" -> cfPoolSize = Integer.parseInt(value);
                    case "failure-rate" -> failureRate = Double.parseDouble(value);
                    case "blacklist-rate" -> blacklistRate = Double.parseDouble(value);
                    case "read-timeout" -> readTimeoutMs = Long.parseLong(value);
                    case "max-attempts" -> maxAttempts = Integer.parseInt(value);
                    case "approaches" -> approaches = parseApproaches(value);
                    case "seed" -> seed = Long.parseLong(value);
                    case "phase-timeout" -> phaseTimeout = Duration.ofSeconds(Long.parseLong(value));
                    case "report" -> reportFile = Path.of(value);
                    default -> throw new IllegalArgumentException("Unknown option --" + key);
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(
                        "Invalid number for --" + key + ": '" + value + "'", e);
            }
        }

        private static List<ScoringApproach> parseApproaches(String value) {
            return List.copyOf(Arrays.stream(value.split(","))
                    .filter(token -> !token.isBlank())
                    .map(ScoringApproach::fromAlias)
                    .collect(Collectors.toCollection(LinkedHashSet::new)));
        }

        private BenchmarkConfig build() {
            return new BenchmarkConfig(requests, warmupRequests, minDelayMs, maxDelayMs, poolSize,
                    cfPoolSize, failureRate, blacklistRate, readTimeoutMs, maxAttempts, approaches,
                    seed, phaseTimeout, reportFile, help);
        }
    }
}
