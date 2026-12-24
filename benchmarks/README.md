# Detail export benchmark

[DetailBenchmark.java](DetailBenchmark.java) uses a single lazy Java data source with eight columns, two dates, alternating styles, numeric formats and escaped text. A counting output stream retains no workbook bytes. This measures generation and ZIP compression on the writing thread. It excludes database, network and disk latency.

## Reproduce

Build the library first with `mvn clean verify`. Use the same OpenJDK or Zulu JDK, machine and heap for both versions. For a baseline, compile this same file against the classes from [bed3c4b](https://github.com/ChrisLee0/SheetWeave/tree/bed3c4b037f4f9c1dbfd5ced471e2c5693e46aed).

```sh
mkdir -p target/bench
javac -encoding UTF-8 -cp target/classes -d target/bench benchmarks/DetailBenchmark.java
for fmt in XLSX XLSB
do
  java -Xms32m -Xmx32m -cp target/bench:target/classes DetailBenchmark "$fmt" 200000
done
```

The first 50,000 rows warm up the JVM. Use the median of the next three runs. The allocation counter uses the HotSpot extension `com.sun.management.ThreadMXBean` only in this standalone program. Allocation per row measures cumulative thread allocation divided by row count. It does not measure peak heap or total process memory.

## Measurements

Two runs on Linux using Zulu OpenJDK 8u514, 200,000 data rows each. Each pair of times shows the medians from two independent JVMs. ZIP sizes apply to this dataset. The timing spread reflects JIT and host load.

| Format | Revision | Elapsed ms | Allocated bytes per data row | ZIP bytes |
|---|---|---:|---:|---:|
| XLSX | bed3c4b | 2,295 / 2,057 | 3,218 | 7,602,050 |
| XLSX | Refactored | 2,096 / 1,625 | 336 | 7,489,380 |
| XLSB | bed3c4b | 812 / 727 | 1,175 | 2,424,750 |
| XLSB | Refactored | 628 / 558 | 167 | 2,424,750 |

The largest changes are cursor-local style IDs, integer serials for dates without a time fraction, and direct A1 address and row encoding in XLSX. A different mix of long text, formulas, rich strings and format diversity will give different results.

## Page boundaries and bounded heap

Compile [StreamingReport.java](../examples/StreamingReport.java) as in the [examples](../examples/README.md). This separate check writes two synthetic columns to disk. It deliberately includes no JDBC driver or HTTP stack.

```sh
java -Xms16m -Xmx32m -cp target/examples:target/classes StreamingReport XLSB 12000000
java -Xms16m -Xmx32m -cp target/examples:target/classes StreamingReport XLSX 12000000
```

Each format produced twelve data sheets followed by a summary with 12,000,000 rows counted. The test checked ZIP integrity, the first and last ID on every page and the final total. The XLSX file was 171,282,058 bytes and the XLSB file was 85,596,184 bytes. A separate 1,000,001-row run checked every ID across the split. Re-run with production-like row widths and cardinalities before planning capacity.

## Functional export measurements

Run on Linux, Zulu 8u442, `-Xmx64m`, counting output stream. One run per size with a 100-row sample, 42 numeric fields, INI and a no-op check. Input creation is lazy. Measurements include ZIP encoding and exclude destination I/O.

```sh
javac -cp target/classes -d target/classes benchmarks/WideBenchmark.java
java -Xmx64m -cp target/classes WideBenchmark 2000001 sampled
java -Xmx64m -cp target/classes WideBenchmark 1000000
```

| Data rows | Width | Sheets | ZIP bytes | Elapsed ms | GC ms |
|---:|---|---:|---:|---:|---:|
| 10,000 | sampled | 1 | 1,507,330 | 252 | 0 |
| 100,000 | sampled | 1 | 15,268,452 | 2,122 | 7 |
| 1,000,000 | sampled | 1 | 152,101,447 | 19,193 | 58 |
| 2,000,001 | sampled | 3 | 312,083,973 | 39,846 | 147 |
| 1,000,000 | fixed | 1 | 152,101,424 | 19,919 | 94 |

Three styles were recorded throughout. The separate eight-field DetailBenchmark at 100,000 rows produced 3,750,854 bytes and 337 allocated bytes per row both before and after. Initial median times were 490 and 548 ms on a shared host. Treat these samples as scale checks. They do not establish an improvement. The heap flag is a ceiling, not measured peak occupancy.

## Repeated style combinations

Compile [StyleBenchmark.java](StyleBenchmark.java) against both 34a7c4b and the current classes. Run `java -Xmx64m -cp target/classes:target/bench StyleBenchmark` after compiling with `javac -cp target/classes -d target/bench benchmarks/StyleBenchmark.java`. The benchmark uses 10,000 rows × 42 numeric columns, a counting sink and XLSX on Zulu 8u442. Three JVMs per version, three measured runs per JVM after warmup. Medians below describe this synthetic workload. Allocation is cumulative for the writing thread divided by data cells.

| Variant | Previous ms | Current ms | Previous B/cell | Current B/cell |
| --- | ---: | ---: | ---: | ---: |
| 0 · Column defaults | 204 | 198 | 16 | 16 |
| 1 · One precomposed style per Cell | 307 | 213 | 664 | 56 |
| 2 · Three chained styles per Cell | 326 | 229 | 792 | 81 |

Each run produced 1,464,227 bytes and three styles. Time varies with host load. Prefer column defaults on a fixed schema.

[StreamingStyleReport](../examples/StreamingStyleReport.java) wrote 1,000,001 data rows × 15 columns from a Java stream to an OutputStream at `-Xmx32m`. Both formats produced two sheets and six styles. A single run produced 56,664,785 XLSX bytes in 8,357 ms and 11,399,754 XLSB bytes in 2,480 ms. These checks exclude database and network latency. The heap setting is a cap, not measured peak usage.

## XLSX measurements and shutdown

The current [WideBenchmark](WideBenchmark.java) enables `measure()`. One Zulu 8u442 run with `-Xmx32m`, 100,000 rows, 42 columns and a 100-row sample wrote 15,268,452 bytes in 1,978 ms.

| Phase | Wall time (ms, truncated) | Highest sampled JVM heap (bytes) | Samples |
| --- | ---: | ---: | ---: |
| Layout | 5 | 4,517,248 | 2 |
| Rows | 1,968 | 10,035,264 | 101 |
| Finalizing | 1 | 6,593,728 | 2 |

These sparse JVM-wide measurements can miss peaks. They do not isolate this export. A separate 1,000,001-row XLSX stream with 15 columns at the same heap setting took 8,219 ms and produced two worksheets, six styles and 56,664,785 bytes. The StyleBenchmark rerun measured 16, 64 and 89 allocated bytes per cell in variants 0, 1 and 2. Adding a role reference to Cell increased allocations in the two inline cases by 8 bytes per cell on this JVM. Prefer field styles for large tables.

```sh
mkdir -p target/bench
javac -encoding UTF-8 -cp target/classes -d target/bench examples/*.java benchmarks/*.java
java -Xmx32m -cp target/classes:target/bench WideBenchmark 100000 sampled
java -Xmx32m -cp target/classes:target/bench StreamingStyleReport 1000001 XLSX
java -Xmx32m -cp target/classes:target/bench ShutdownBenchmark
```

[ShutdownBenchmark](ShutdownBenchmark.java) uses a simulated forward-only JDBC cursor. A blocked read prevents a 1 ms shutdown deadline from succeeding. Dispatching cancellation on a separate executor with 50 ms simulated delay took 54 ms through cleanup in one run. Measure against the actual driver, database and network before setting a deployment timeout.

## Fixed-width mixed data

[MixedBenchmark.java](MixedBenchmark.java) generates IDs, bilingual text including long notes, dates, numbers, percentages and nulls across 42 fields. It uses alternating backgrounds and a row predicate, verifies callback counts and page boundaries and disables sampling. The output is counted and discarded. The benchmark includes ZIP encoding and synthetic input generation. It excludes SQL Server, disk, network and workbook opening time.

```sh
mkdir -p target/bench
javac -encoding UTF-8 -cp target/classes -d target/bench benchmarks/MixedBenchmark.java
java -Xmx32m -cp target/classes:target/bench MixedBenchmark 12000000 1
java -Xmx32m -cp target/classes:target/bench MixedBenchmark 100000 3 3
```

On Zulu 8u442 one 12,000,000-row run at level 1 wrote 12 sheets, 18 styles and 2,966,400,069 bytes in 91,841 ms. Peak sampled JVM heap in the rows phase was 12,290,864 bytes. Three concurrent level 3 jobs with 100,000 rows each took 1,719 to 1,793 ms per job in a single JVM. These are workload-specific observations. Run representative tests with the intended driver and output destination.

After moving optional cell metadata out of the common path, StyleBenchmark measured 16, 56 and 81 allocated bytes per cell respectively for the three variants on this JVM. A separate 1,000,001-row, 15-column XLSX stream took 8,056 ms with the default compression level.
