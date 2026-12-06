package ua.kpi.comsys.vthreads;

/**
 * Metrics of one approach's execution phase.
 *
 * @param approach               measured approach
 * @param approachName           detailed name (with pool sizes)
 * @param requests               requests in the execution phase
 * @param totalTimeMs            wall-clock duration of the phase
 * @param throughput             completed requests per second
 * @param latency                end-to-end latency (submit to completion, including queueing)
 * @param avgProcessingMs        mean {@link ScoringVerdict#processingTimeMs()}: time inside the
 *                               engine (for CompletableFuture it includes I/O pool queueing)
 * @param baselineThreads        live JVM threads before the engine was created
 * @param peakThreads            {@code ThreadMXBean.getPeakThreadCount()} during the run
 * @param startedPlatformThreads platform threads started from engine creation to phase end
 * @param heapBaselineMb         used heap before the phase (after GC)
 * @param heapAfterMb            used heap right after the phase
 * @param heapPeakMb             highest sampled used heap during the phase
 * @param approved               approved applications
 * @param rejected               rejected applications (including fail-safe rejections)
 * @param failSafeRejections     rejections caused by unavailable agencies
 * @param errors                 requests that completed exceptionally
 */
public record BenchmarkResult(
        ScoringApproach approach,
        String approachName,
        int requests,
        double totalTimeMs,
        double throughput,
        LatencyStats latency,
        double avgProcessingMs,
        int baselineThreads,
        int peakThreads,
        long startedPlatformThreads,
        long heapBaselineMb,
        long heapAfterMb,
        long heapPeakMb,
        long approved,
        long rejected,
        long failSafeRejections,
        long errors
) {
}
