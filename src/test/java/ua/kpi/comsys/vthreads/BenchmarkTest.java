package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Benchmark infrastructure: configuration, request generation, statistics and the runner. */
class BenchmarkTest {

    @Test
    void defaultConfigurationMatchesSpecification() {
        BenchmarkConfig config = BenchmarkConfig.parse();

        assertEquals(10_000, config.requests());
        assertEquals(1_000, config.warmupRequests());
        assertEquals(300, config.minDelayMs());
        assertEquals(700, config.maxDelayMs());
        assertEquals(10, config.poolSize());
        assertEquals(List.of(ScoringApproach.values()), config.approaches());
        assertNull(config.reportFile());
    }

    @Test
    void parsesOverrides() {
        BenchmarkConfig config = BenchmarkConfig.parse("--requests=500", "--warmup=0",
                "--min-delay=1", "--max-delay=5", "--approaches=vt,threadpool,vt",
                "--failure-rate=0", "--report=build/report.md", "--cf-pool-size=8");

        assertEquals(500, config.requests());
        assertEquals(0, config.warmupRequests());
        assertEquals(Duration.ofMillis(5), config.simulationSettings().maxLatency());
        assertEquals(List.of(ScoringApproach.VIRTUAL_THREADS, ScoringApproach.THREAD_POOL),
                config.approaches());
        assertEquals(Path.of("build/report.md"), config.reportFile());
        assertEquals(8, config.cfPoolSize());
    }

    @Test
    void rejectsInvalidArguments() {
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("--requests=0"));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("--requests=abc"));
        assertThrows(IllegalArgumentException.class,
                () -> BenchmarkConfig.parse("--min-delay=10", "--max-delay=5"));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("--unknown=1"));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("requests=1"));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("--approaches=x"));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("--failure-rate=2"));
        assertTrue(BenchmarkConfig.parse("--help").help());
    }

    @Test
    void generatorIsReproducibleAndProducesValidRequests() {
        List<CreditRequest> first = CreditRequestGenerator.generate(1_000, 5);
        List<CreditRequest> second = CreditRequestGenerator.generate(1_000, 5);

        assertEquals(first, second);
        assertNotEquals(first, CreditRequestGenerator.generate(1_000, 6));
        first.forEach(request -> assertDoesNotThrow(() -> CreditRequestValidator.validate(request)));
    }

    @Test
    void percentilesUseNearestRank() {
        long[] nanos = new long[100];
        for (int i = 0; i < nanos.length; i++) {
            nanos[nanos.length - 1 - i] = (i + 1) * 1_000_000L; // 1..100 ms, unsorted
        }

        LatencyStats stats = LatencyStats.fromNanos(nanos);

        assertEquals(100, stats.count());
        assertEquals(1.0, stats.min());
        assertEquals(50.0, stats.p50());
        assertEquals(95.0, stats.p95());
        assertEquals(99.0, stats.p99());
        assertEquals(100.0, stats.max());
        assertEquals(50.5, stats.mean(), 1e-9);
    }

    @Test
    void percentileOfSingleSample() {
        LatencyStats stats = LatencyStats.fromNanos(new long[] {7_000_000L});
        assertEquals(7.0, stats.p50());
        assertEquals(7.0, stats.p99());
        assertThrows(IllegalArgumentException.class, () -> LatencyStats.fromNanos(new long[0]));
    }

    @Test
    void runnerMeasuresAllApproachesAndReportsComparison() {
        BenchmarkConfig config = BenchmarkConfig.parse("--requests=300", "--warmup=30",
                "--min-delay=1", "--max-delay=3", "--failure-rate=0", "--cf-pool-size=16");
        var buffer = new ByteArrayOutputStream();
        var out = new PrintStream(buffer, true, StandardCharsets.UTF_8);

        List<BenchmarkResult> results = new PerformanceBenchmarkMain(config, out).run();

        assertEquals(3, results.size());
        for (BenchmarkResult result : results) {
            assertEquals(300, result.requests());
            assertEquals(300, result.approved() + result.rejected());
            assertEquals(0, result.errors());
            assertEquals(0, result.failSafeRejections());
            assertTrue(result.throughput() > 0);
            assertTrue(result.latency().p50() <= result.latency().p95());
            assertTrue(result.latency().p95() <= result.latency().p99());
            assertTrue(result.peakThreads() >= result.baselineThreads());
            assertTrue(result.heapPeakMb() >= 0);
        }
        // identical inputs and deterministic agencies => identical decisions
        assertEquals(1, results.stream().map(BenchmarkResult::approved).distinct().count());

        String console = buffer.toString(StandardCharsets.UTF_8);
        assertTrue(console.contains("Throughput"));
        assertTrue(console.contains("| VirtualThreads"));
        String markdown = BenchmarkReport.toMarkdown(config, results);
        assertTrue(markdown.contains("## Comparison"));
        assertTrue(markdown.contains("| ThreadPool"));
    }
}
