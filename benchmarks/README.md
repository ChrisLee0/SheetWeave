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
