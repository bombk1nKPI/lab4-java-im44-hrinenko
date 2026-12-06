package ua.kpi.comsys.vthreads;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Executor utilities shared by the engines.
 */
final class ExecutorSupport {

    /** Upper bound for a graceful shutdown before running tasks are interrupted. */
    static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(30);

    private ExecutorSupport() {
    }

    /**
     * Fixed-size {@link ThreadPoolExecutor} of named platform (OS) threads with an unbounded
     * queue.
     *
     * @param namePrefix thread name prefix, a counter is appended
     * @param size       number of threads
     * @return new executor
     */
    static ThreadPoolExecutor fixedPlatformPool(String namePrefix, int size) {
        if (size < 1) {
            throw new IllegalArgumentException("Pool size must be >= 1, got " + size);
        }
        return new ThreadPoolExecutor(size, size, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(),
                Thread.ofPlatform().name(namePrefix, 0).factory());
    }

    /**
     * Runs {@code task} on {@code executor} and exposes the result as a
     * {@link CompletableFuture} completion handle. The handle is only a way to observe
     * completion; the work itself runs entirely on {@code executor}.
     *
     * @param executor executor that runs the task
     * @param task     task to run
     * @param <T>      result type
     * @return handle completed with the task result or its exception
     */
    static <T> CompletableFuture<T> completionHandle(ExecutorService executor, Supplier<T> task) {
        CompletableFuture<T> handle = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    handle.complete(task.get());
                } catch (Throwable failure) {
                    handle.completeExceptionally(failure);
                }
            });
        } catch (RuntimeException rejected) {
            handle.completeExceptionally(rejected);
        }
        return handle;
    }

    /**
     * Graceful shutdown: stop accepting tasks, wait for the running ones, and interrupt them
     * if they do not finish within {@link #SHUTDOWN_TIMEOUT}. Never waits indefinitely.
     *
     * @param executor executor to shut down
     */
    static void shutdownGracefully(ExecutorService executor) {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(SHUTDOWN_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                executor.shutdownNow();
                executor.awaitTermination(SHUTDOWN_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
