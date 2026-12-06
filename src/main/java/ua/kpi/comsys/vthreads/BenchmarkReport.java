package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Formats benchmark results: detailed block per approach and a comparison table
 * (Markdown-compatible, so the same text is used for the console and for the report file).
 */
public final class BenchmarkReport {

    private BenchmarkReport() {
    }

    /**
     * Detailed metrics of one approach, one metric per line.
     *
     * @param result metrics
     * @return multi-line text
     */
    public static String details(BenchmarkResult result) {
        LatencyStats latency = result.latency();
        return String.join(System.lineSeparator(),
                format("    Total time ............. %.2f s", result.totalTimeMs() / 1000),
                format("    Throughput ............. %.2f ops/sec", result.throughput()),
                format("    Latency, end-to-end .... p50 = %.1f ms | p95 = %.1f ms | p99 = %.1f ms"
                        + " | max = %.1f ms", latency.p50(), latency.p95(), latency.p99(), latency.max()),
                format("    Avg processing time .... %.1f ms (ScoringVerdict.processingTimeMs, mean)",
                        result.avgProcessingMs()),
                format("    Platform threads ....... peak = %d (baseline %d), started by approach = %d",
                        result.peakThreads(), result.baselineThreads(), result.startedPlatformThreads()),
                format("    Heap usage ............. after = %d MB, peak = %d MB (baseline %d MB)",
                        result.heapAfterMb(), result.heapPeakMb(), result.heapBaselineMb()),
                format("    Verdicts ............... approved = %d, rejected = %d"
                                + " (fail-safe %d), errors = %d",
                        result.approved(), result.rejected(), result.failSafeRejections(),
                        result.errors()));
    }

    /**
     * Comparison table of all measured approaches. Speed-up is relative to the first row.
     *
     * @param results results in execution order
     * @return Markdown table
     */
    public static String comparisonTable(List<BenchmarkResult> results) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[] {"Approach", "Time, s", "Throughput, ops/s", "p50, ms", "p95, ms",
                "p99, ms", "Peak threads", "Heap after, MB", "Heap peak, MB", "Approved",
                "Speed-up"});
        double reference = results.getFirst().totalTimeMs();
        for (BenchmarkResult r : results) {
            rows.add(new String[] {
                    r.approach().label(),
                    format("%.2f", r.totalTimeMs() / 1000),
                    format("%.1f", r.throughput()),
                    format("%.1f", r.latency().p50()),
                    format("%.1f", r.latency().p95()),
                    format("%.1f", r.latency().p99()),
                    Integer.toString(r.peakThreads()),
                    Long.toString(r.heapAfterMb()),
                    Long.toString(r.heapPeakMb()),
                    Long.toString(r.approved()),
                    format("x%.1f", reference / r.totalTimeMs())});
        }
        return renderTable(rows);
    }

    /**
     * Full Markdown report with configuration, comparison table and per-approach details.
     *
     * @param config  benchmark configuration
     * @param results measured results
     * @return Markdown document
     */
    public static String toMarkdown(BenchmarkConfig config, List<BenchmarkResult> results) {
        StringBuilder md = new StringBuilder();
        md.append("# Benchmark report\n\n");
        environment(config).lines().forEach(line -> md.append("- ").append(line).append('\n'));
        md.append("\n## Comparison\n\n").append(comparisonTable(results)).append('\n');
        md.append("\n## Details\n");
        for (BenchmarkResult r : results) {
            md.append("\n### ").append(r.approachName()).append("\n\n```\n")
                    .append(details(r).replace(System.lineSeparator(), "\n"))
                    .append("\n```\n");
        }
        return md.toString();
    }

    /**
     * Description of the JVM and the benchmark parameters.
     *
     * @param config benchmark configuration
     * @return one item per line
     */
    public static String environment(BenchmarkConfig config) {
        Runtime runtime = Runtime.getRuntime();
        return String.join("\n",
                format("Java: %s (%s), OS: %s %s",
                        Runtime.version(), System.getProperty("java.vendor"),
                        System.getProperty("os.name"), System.getProperty("os.arch")),
                format("CPU cores: %d, max heap: %d MB",
                        runtime.availableProcessors(), PhaseMonitor.toMegabytes(runtime.maxMemory())),
                format("Requests: %d (warm-up %d), agency latency %d-%d ms, 3 agencies per request",
                        config.requests(), config.warmupRequests(),
                        config.minDelayMs(), config.maxDelayMs()),
                format("I/O failure rate %.1f%%, blacklist rate %.1f%%, attempts per call %d,"
                                + " read timeout %d ms",
                        config.failureRate() * 100, config.blacklistRate() * 100,
                        config.maxAttempts(), config.readTimeoutMs()),
                format("ThreadPool size %d, CompletableFuture I/O pool %d, seed %d",
                        config.poolSize(), config.cfPoolSize(), config.seed()));
    }

    private static String renderTable(List<String[]> rows) {
        int columns = rows.getFirst().length;
        int[] widths = new int[columns];
        for (String[] row : rows) {
            for (int c = 0; c < columns; c++) {
                widths[c] = Math.max(widths[c], row[c].length());
            }
        }
        StringBuilder table = new StringBuilder();
        for (int r = 0; r < rows.size(); r++) {
            appendRow(table, rows.get(r), widths);
            if (r == 0) {
                String[] separator = new String[columns];
                for (int c = 0; c < columns; c++) {
                    // first column left-aligned, numeric columns right-aligned
                    separator[c] = c == 0 ? "-".repeat(widths[c]) : "-".repeat(widths[c] - 1) + ":";
                }
                appendRow(table, separator, widths);
            }
        }
        return table.toString();
    }

    private static void appendRow(StringBuilder table, String[] cells, int[] widths) {
        table.append('|');
        for (int c = 0; c < cells.length; c++) {
            String cell = cells[c];
            String padding = " ".repeat(widths[c] - cell.length());
            table.append(' ').append(c == 0 ? cell + padding : padding + cell).append(" |");
        }
        table.append('\n');
    }

    private static String format(String pattern, Object... args) {
        return String.format(Locale.ROOT, pattern, args);
    }
}
