# Runnable examples

From the repository root, with Maven and JDK 8+ installed (Linux/macOS):

```sh
mvn clean verify
mkdir -p target/examples
javac -encoding UTF-8 -cp "target/classes" -d target/examples examples/SalesReport.java
java -cp "target/examples:target/classes" SalesReport
```

[QuickStart.java](QuickStart.java) creates `target/orders.xlsx` using the typed detail API. [HybridReport.java](HybridReport.java) combines a [summary template](hybrid/Summary.sw.xml) with a single iterator of five rows. In `target/hybrid.xlsx`, check the summary link and the three detail pages containing 2, 2 and 1 data rows.

[SalesReport.java](SalesReport.java) creates `target/sales.xlsx`. Windows uses `;` instead of `:` as the classpath separator; you can also run `SalesReport.main` from an IDE with this Maven project on its classpath.

The template and stylesheet are shared with round-trip tests in `examples/sales` to keep examples exercised by CI.

## Cell formats and rich text

Run `java -cp target/examples:target/classes FormatReport` for `target/formats.xlsx` and `java -cp target/examples:target/classes RichReport` for `target/rich.xlsx`. These examples show explicit writer ownership and per-cell overrides.

## One million rows

```sh
javac -encoding UTF-8 -cp target/classes -d target/examples examples/StreamingReport.java
java -Xmx32m -cp target/examples:target/classes StreamingReport XLSX
java -Xmx32m -cp target/examples:target/classes StreamingReport XLSB
```

Compare `target/large.xlsx` and `target/large.xlsb`. Each contains 1,000,001 data rows across two sheets. The first page ends with ID 999999. The second page contains ID 1000000. The Summary sheet contains the total. Pass an optional second argument to change the row count. The writer uses one iterator and repeats the frozen, filterable header on each data sheet. See [larger runs](../benchmarks/README.md).

## Component composition

Compile `examples/ComponentReport.java` as above. Include the examples directory for XML and SCSS resources.

```sh
javac -encoding UTF-8 -cp target/classes -d target/examples examples/ComponentReport.java
java -Xmx32m -cp target/examples:target/classes:examples ComponentReport 1000000
```

Omit the count for a twelve-row preview. Both formats use one compiled template and fresh inputs. Inspect `target/comparison.xlsx`, `target/comparison.xlsb` and the generated editor schemas under `target/schema/`.

## Two-sheet order delivery report

[DeliveryReport.java](DeliveryReport.java) registers [Summary](delivery/Summary.sw.xml) and [Details](delivery/Details.sw.xml)
as XML components. Both use [Report.scss](delivery/Report.scss). The [workbook](delivery/Report.sw.xml)
freezes the header and first two columns on Details. From the repository root after Maven verification, run

```sh
mkdir -p target/examples
javac -encoding UTF-8 -cp target/classes -d target/examples examples/DeliveryReport.java
java -cp target/examples:target/classes:examples DeliveryReport XLSX
java -cp target/examples:target/classes:examples DeliveryReport XLSB
```

Open `target/Delivery-Report.xlsx` or `target/Delivery-Report.xlsb`. The default sample contains 72 fictional orders across six warehouses.
A delivery is delayed only when its actual date is later than its expected date.
The total row shows 54 on time and 18 delayed. Totals are computed at export time.
Changing the detail cells in Excel will not recalculate them.

For a database export, reuse the compiled plan, query grouped counts before opening the detail
cursor and pass both to `DeliveryReport.write`. Use the same snapshot, filters and counting unit for
both queries. Keep the cursor and its transaction open until writing completes. The caller closes
the cursor and destination. Only the six grouped rows are materialized in this demonstration.
The detail source is consumed once. Change one `sw:column` in [Details.sw.xml](delivery/Details.sw.xml)
to add, remove or move a column. The header, field, width and formatting travel together.
Both the summary table and details use precomputed odd and even colors. Dates and numbers
remain typed. For a large synthetic run use the optional second argument. This overwrites
the example output, so run it in a scratch build directory.

```sh
java -Xmx32m -cp target/examples:target/classes:examples DeliveryReport XLSB 1000000
```

The example supports up to 1,048,575 detail rows plus its header. For larger exports, use the hybrid pattern to keep the XML cover and page the Java detail section.

## Encrypted delivery with protected, filterable cells

Provide two different passwords in the environment variables `SHEETWEAVE_OPEN` and `SHEETWEAVE_EDIT`. Use disposable values for testing. From the project root after Maven verification, run

```sh
mkdir -p target/examples
javac -encoding UTF-8 -cp target/classes -d target/examples examples/ProtectedReport.java
java -cp target/examples:target/classes ProtectedReport XLSX
java -cp target/examples:target/classes ProtectedReport XLSB
```

Open `target/protected.xlsx` or `target/protected.xlsb` with the first password. Filter Warehouse to North to see two orders. Editing a locked cell requires unprotecting the sheet with the second password.

## Reusable dropdowns

```sh
javac -encoding UTF-8 -cp target/classes -d target/examples examples/DropdownReport.java
java -cp target/examples:target/classes DropdownReport
```

Open `target/dropdown.xlsx` or `target/dropdown.xlsb`. In Orders, only the three status cells are editable under protection. In Entry, the same options apply from B2 through the last Excel row. Type an unknown status to see the error message. The hidden list sheet contains the shared options.

## Formulas and two link representations

```sh
javac -encoding UTF-8 -cp target/classes -d target/examples examples/LinkReport.java
java -cp target/examples:target/classes LinkReport
```

Open `target/links.xlsx` or `target/links.xlsb`. Orders includes calculated totals, native links in column E and default formula links in column F. Info shows internal navigation using rich text and formulas. External destinations are fictional examples.

## Links from XML without link objects in the DTO

[XmlLinkReport.java](XmlLinkReport.java) loads [links/Report.sw.xml](links/Report.sw.xml) from the classpath.

```sh
mkdir -p target/examples
javac -encoding UTF-8 -cp target/classes -d target/examples examples/XmlLinkReport.java
java -cp target/examples:target/classes:examples XmlLinkReport
```

Open `target/xml-links.xlsx` or `target/xml-links.xlsb`. Summary demonstrates fixed, bound and native rich links. Orders uses direct fields and a URL template with spaces and non-ASCII query values.
