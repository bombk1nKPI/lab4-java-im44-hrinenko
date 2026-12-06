package ua.kpi.comsys.vthreads;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Load benchmark of the three concurrency models of the financial scoring service.
 *
 * <p>For every approach (ThreadPoolExecutor, CompletableFuture, Virtual Threads):
 * <ol>
 *   <li><b>Warm-up phase</b>: 1 000 requests to let the JIT compiler optimise hot code;</li>
 *   <li><b>Execution phase</b>: 10 000 requests submitted at once and processed
 *       concurrently;</li>
 *   <li><b>Metrics</b>: throughput (ops/sec), p50/p95/p99 latency, peak platform thread count
 *       ({@code ThreadMXBean.getPeakThreadCount()}) and heap usage
 *       ({@code (totalMemory - freeMemory) / (1024 * 1024)}).</li>
 * </ol>
 * All approaches process the same generated requests, so their verdicts can be compared.
 *
 * <p>Run: {@code ./gradlew run}; options: {@code ./gradlew run --args="--help"}.
 */
public final class PerformanceBenchmarkMain {

    private final BenchmarkConfig config;
    private final PrintStream out;

    /**
     * Creates the benchmark.
     *
     * @param config parameters
     * @param out    console output
     */
    public PerformanceBenchmarkMain(BenchmarkConfig config, PrintStream out) {
        this.config = config;
        this.out = out;
    }

    /**
     * Entry point.
     *
     * @param args {@code --key=value} options, see {@link BenchmarkConfig#usage()}
     */
    public static void main(String[] args) {
        BenchmarkConfig config;
        try {
            config = BenchmarkConfig.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Invalid arguments: " + e.getMessage());
            System.err.println();
            System.err.println(BenchmarkConfig.usage());
            System.exit(2);
            return;
        }
        if (config.help()) {
            System.out.println(BenchmarkConfig.usage());
            return;
        }
        List<BenchmarkResult> results = new PerformanceBenchmarkMain(config, System.out).run();
        if (config.reportFile() != null) {
            writeReport(config, results, config.reportFile());
        }
    }

    /**
     * Runs all configured approaches and prints the per-approach metrics and the final
     * comparison table.
     *
     * @return results in execution order
     */
    public List<BenchmarkResult> run() {
        out.println("=== Financial scoring benchmark: variant 2 (Scoring & Blacklist Validation) ===");
        out.println(BenchmarkReport.environment(config));
        out.println();

        List<CreditAgency> agencies =
                CreditAgencies.simulated(config.simulationSettings(), config.maxAttempts());
        List<CreditRequest> warmup =
                CreditRequestGenerator.generate(config.warmupRequests(), config.seed() + 1);
        List<CreditRequest> load = CreditRequestGenerator.generate(config.requests(), config.seed());
        LoadTestRunner runner = new LoadTestRunner(out, config.phaseTimeout());

        List<BenchmarkResult> results = new ArrayList<>();
        List<ScoringApproach> approaches = config.approaches();
        for (int i = 0; i < approaches.size(); i++) {
            ScoringApproach approach = approaches.get(i);
            out.printf("[%d/%d] %s%n", i + 1, approaches.size(), approach.label());
            BenchmarkResult result = runner.measure(approach,
                    () -> approach.create(agencies, config.poolSize(), config.cfPoolSize()),
                    warmup, load);
            out.println("    -> " + result.approachName());
            out.println(BenchmarkReport.details(result));
            out.println();
            results.add(result);
        }

        out.println("=== Comparison (speed-up relative to the first approach) ===");
        out.print(BenchmarkReport.comparisonTable(results));
        out.println();
        out.println("Latency is end-to-end (from submission to verdict, including queueing).");
        out.println("Peak threads counts platform (OS) threads only; virtual threads are not included.");
        return results;
    }

    private static void writeReport(BenchmarkConfig config, List<BenchmarkResult> results, Path file) {
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, BenchmarkReport.toMarkdown(config, results), StandardCharsets.UTF_8);
            System.out.println("Markdown report written to " + file.toAbsolutePath());
        } catch (IOException e) {
            System.err.println("Could not write report to " + file + ": " + e.getMessage());
        }
    }
}
