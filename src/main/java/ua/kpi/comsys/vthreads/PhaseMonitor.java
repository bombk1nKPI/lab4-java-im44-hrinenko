package ua.kpi.comsys.vthreads;

import java.io.PrintStream;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * Background observer of a benchmark phase: samples heap usage to capture its peak and
 * periodically prints progress.
 *
 * <p>It runs on a single <b>platform</b> daemon thread. A virtual thread is avoided on
 * purpose: it would start the virtual-thread scheduler's carrier threads and distort the
 * thread counts of the platform-thread models. The extra thread is the same for every
 * approach, so comparisons remain fair.
 */
final class PhaseMonitor implements AutoCloseable {

    private static final long SAMPLE_INTERVAL_MS = 10;

    private final AtomicLong peakHeapBytes = new AtomicLong();
    private final LongAdder completed;
    private final int total;
    private final PrintStream out;
    private final long progressIntervalNanos;
    private final Thread thread;
    private volatile boolean running = true;

    PhaseMonitor(LongAdder completed, int total, PrintStream out, Duration progressInterval) {
        this.completed = completed;
        this.total = total;
        this.out = out;
        this.progressIntervalNanos = progressInterval.toNanos();
        this.peakHeapBytes.set(usedHeapBytes());
        this.thread = Thread.ofPlatform().daemon().name("benchmark-monitor").start(this::loop);
    }

    /**
     * Used heap according to the assignment formula:
     * {@code Runtime.totalMemory() - Runtime.freeMemory()}.
     *
     * @return used heap in bytes
     */
    static long usedHeapBytes() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    /**
     * Converts bytes to megabytes as the assignment requires: {@code bytes / (1024 * 1024)}.
     *
     * @param bytes byte count
     * @return megabytes
     */
    static long toMegabytes(long bytes) {
        return bytes / (1024 * 1024);
    }

    long peakHeapBytes() {
        return peakHeapBytes.get();
    }

    private void loop() {
        long nextProgress = System.nanoTime() + progressIntervalNanos;
        while (running) {
            peakHeapBytes.accumulateAndGet(usedHeapBytes(), Math::max);
            if (System.nanoTime() >= nextProgress) {
                out.printf("      ... %,d / %,d requests completed%n", completed.sum(), total);
                nextProgress += progressIntervalNanos;
            }
            try {
                TimeUnit.MILLISECONDS.sleep(SAMPLE_INTERVAL_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    @Override
    public void close() {
        running = false;
        thread.interrupt();
        try {
            thread.join(Duration.ofSeconds(1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        peakHeapBytes.accumulateAndGet(usedHeapBytes(), Math::max);
    }
}
