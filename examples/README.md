# Run the example

From the repository root, with Maven and JDK 8+ installed (Linux/macOS):

```sh
mvn clean verify
mkdir -p target/examples
javac -encoding UTF-8 -cp "target/classes" -d target/examples examples/SalesReport.java
java -cp "target/examples:target/classes" SalesReport
```

Open `target/sales.xlsx`. Windows uses `;` instead of `:` as the classpath separator; you can also run `SalesReport.main` from an IDE with this Maven project on its classpath.

The template and stylesheet are shared with round-trip tests in `src/test/resources` to keep examples exercised by CI.

## One million rows

```sh
javac -encoding UTF-8 -cp target/classes -d target/examples examples/StreamingReport.java
java -Xmx32m -cp target/examples:target/classes StreamingReport XLSX
java -Xmx32m -cp target/examples:target/classes StreamingReport XLSB
```

Compare `target/large.xlsx` and `target/large.xlsb`. Each contains 1,000,001 data rows across two sheets. The first page ends with ID 999999. The second page includes ID 1000000 and the total.

## Component composition

Compile `examples/ComponentReport.java` as above. Include the examples directory for XML and SCSS resources.

```sh
javac -encoding UTF-8 -cp target/classes -d target/examples examples/ComponentReport.java
java -Xmx32m -cp target/examples:target/classes:examples ComponentReport 1000000
```

Omit the count for a twelve-row preview. Both formats use one compiled template and fresh inputs. Inspect `target/comparison.xlsx`, `target/comparison.xlsb` and the generated editor schemas under `target/schema/`.

## Two-sheet SLA report

[SlaReport.java](SlaReport.java) registers [Summary](sla/Summary.sw.xml) and [Details](sla/Details.sw.xml)
as XML components. Both use [Report.scss](sla/Report.scss). The [workbook](sla/Report.sw.xml)
freezes the header and first two columns on Details. From the repository root after Maven verification, run

```sh
mkdir -p target/examples
javac -encoding UTF-8 -cp target/classes -d target/examples examples/SlaReport.java
java -cp target/examples:target/classes:examples SlaReport XLSX
java -cp target/examples:target/classes:examples SlaReport XLSB
```

Open `target/SLA-Report.xlsx` or `target/SLA-Report.xlsb`. Expect 6 departments and 72 open findings.
The fictional snapshot uses 2026-12-23 as the reporting date. A due date earlier than that date is
out of SLA. The total row contains 35 in SLA and 37 out of SLA. These are values computed from
the grouped data at export time. Changing the detail cells in Excel will not recalculate them.

For a database export, reuse the compiled plan, query grouped counts before opening the detail
cursor and pass both to `SlaReport.write`. Use the same snapshot, filters and counting unit for
both queries. Keep the cursor and its transaction open until writing completes. The caller closes
the cursor and destination. Only the six grouped rows are materialized in this demonstration.
The detail source is consumed once. Change one `sw:column` in [Details.sw.xml](sla/Details.sw.xml)
to add, remove or move a column. The header, field, width and formatting travel together.
Both the summary table and details use precomputed odd and even colors. Dates and numbers
remain typed. For a large synthetic run use the optional second argument. This overwrites
the example output, so run it in a scratch build directory.

```sh
java -Xmx32m -cp target/examples:target/classes:examples SlaReport XLSB 1000000
```

The example supports up to 1,048,575 detail rows plus its header. Partition larger exports before rendering.
