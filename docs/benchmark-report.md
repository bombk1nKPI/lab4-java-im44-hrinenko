# Benchmark report

- Java: 25.0.1+8-27 (Oracle Corporation), OS: Windows 10 amd64
- CPU cores: 32, max heap: 8128 MB
- Requests: 10000 (warm-up 1000), agency latency 300-700 ms, 3 agencies per request
- I/O failure rate 1.0%, blacklist rate 2.0%, attempts per call 2, read timeout 1000 ms
- ThreadPool size 10, CompletableFuture I/O pool 200, seed 42

## Comparison

| Approach          | Time, s | Throughput, ops/s |  p50, ms |  p95, ms |  p99, ms | Peak threads | Heap after, MB | Heap peak, MB | Approved | Speed-up |
| ----------------- | ------: | ----------------: | -------: | -------: | -------: | -----------: | -------------: | ------------: | -------: | -------: |
| ThreadPool        |  615.41 |              16.2 | 308284.3 | 584729.5 | 609208.9 |           48 |             10 |            11 |     2070 |     x1.0 |
| CompletableFuture |   77.14 |             129.6 |  38354.4 |  72477.1 |  75554.9 |          208 |             27 |            27 |     2067 |     x8.0 |
| VirtualThreads    |    2.03 |            4936.9 |    621.8 |    696.7 |   1389.5 |           42 |             93 |            93 |     2070 |   x303.8 |


## Details

### ThreadPoolExecutor (10 platform threads)

```
    Total time ............. 615.41 s
    Throughput ............. 16.25 ops/sec
    Latency, end-to-end .... p50 = 308284.3 ms | p95 = 584729.5 ms | p99 = 609208.9 ms | max = 615381.2 ms
    Avg processing time .... 614.6 ms (ScoringVerdict.processingTimeMs, mean)
    Platform threads ....... peak = 48 (baseline 7), started by approach = 42
    Heap usage ............. after = 10 MB, peak = 11 MB (baseline 3 MB)
    Verdicts ............... approved = 2070, rejected = 7930 (fail-safe 3), errors = 0
```

### CompletableFuture (200-thread I/O pool)

```
    Total time ............. 77.14 s
    Throughput ............. 129.63 ops/sec
    Latency, end-to-end .... p50 = 38354.4 ms | p95 = 72477.1 ms | p99 = 75554.9 ms | max = 77012.3 ms
    Avg processing time .... 38314.3 ms (ScoringVerdict.processingTimeMs, mean)
    Platform threads ....... peak = 208 (baseline 7), started by approach = 202
    Heap usage ............. after = 27 MB, peak = 27 MB (baseline 3 MB)
    Verdicts ............... approved = 2067, rejected = 7933 (fail-safe 6), errors = 0
```

### Virtual Threads (thread per task)

```
    Total time ............. 2.03 s
    Throughput ............. 4936.90 ops/sec
    Latency, end-to-end .... p50 = 621.8 ms | p95 = 696.7 ms | p99 = 1389.5 ms | max = 2002.4 ms
    Avg processing time .... 612.8 ms (ScoringVerdict.processingTimeMs, mean)
    Platform threads ....... peak = 42 (baseline 7), started by approach = 36
    Heap usage ............. after = 93 MB, peak = 93 MB (baseline 3 MB)
    Verdicts ............... approved = 2070, rejected = 7930 (fail-safe 2), errors = 0
```
