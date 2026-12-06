package ua.kpi.comsys.vthreads;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The three concurrency models compared by the benchmark.
 */
public enum ScoringApproach {

    /** Fixed {@code ThreadPoolExecutor} of platform threads. */
    THREAD_POOL("ThreadPool", "threadpool", "tp") {
        @Override
        public ConcurrentScoringEngine create(List<CreditAgency> agencies, int platformPoolSize,
                                              int asyncPoolSize) {
            return new ThreadPoolScoringEngine(agencies, platformPoolSize);
        }
    },

    /** Non-blocking {@code CompletableFuture} pipeline on a platform I/O pool. */
    COMPLETABLE_FUTURE("CompletableFuture", "completablefuture", "cf") {
        @Override
        public ConcurrentScoringEngine create(List<CreditAgency> agencies, int platformPoolSize,
                                              int asyncPoolSize) {
            return new CompletableFutureScoringEngine(agencies, asyncPoolSize);
        }
    },

    /** One virtual thread per request and per agency call. */
    VIRTUAL_THREADS("VirtualThreads", "virtual", "vt") {
        @Override
        public ConcurrentScoringEngine create(List<CreditAgency> agencies, int platformPoolSize,
                                              int asyncPoolSize) {
            return new VirtualThreadScoringEngine(agencies);
        }
    };

    private final String label;
    private final List<String> aliases;

    ScoringApproach(String label, String... aliases) {
        this.label = label;
        this.aliases = List.of(aliases);
    }

    /**
     * Short label for report tables.
     *
     * @return label
     */
    public String label() {
        return label;
    }

    /**
     * Creates an engine of this model.
     *
     * @param agencies         agencies to poll
     * @param platformPoolSize request pool size for {@link #THREAD_POOL}
     * @param asyncPoolSize    I/O pool size for {@link #COMPLETABLE_FUTURE}
     * @return new engine (the caller must close it)
     */
    public abstract ConcurrentScoringEngine create(List<CreditAgency> agencies,
                                                   int platformPoolSize, int asyncPoolSize);

    /**
     * Resolves an approach by one of its aliases ({@code threadpool|tp}, {@code cf},
     * {@code virtual|vt}), case-insensitively.
     *
     * @param alias user input
     * @return matching approach
     * @throws IllegalArgumentException if nothing matches
     */
    public static ScoringApproach fromAlias(String alias) {
        String normalized = alias.trim().toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(approach -> approach.aliases.contains(normalized))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown approach '" + alias + "', expected one of: threadpool, cf, virtual"));
    }
}
