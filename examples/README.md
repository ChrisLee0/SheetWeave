# Java examples

Run from the checkout root on a JDK with Maven.

```sh
mvn clean verify
mkdir -p target/examples
javac -encoding UTF-8 -cp target/classes -d target/examples examples/*.java
export CLASSPATH=target/examples:target/classes
java -Xmx32m StreamingStyleReport 1000001 XLSX
java SharedStyleReport
java ComponentReport
java HybridReport
java -Xmx32m StreamingReport XLSX 1000001
java -Xmx32m StreamingReport XLSB 5000 TEMP_FILE
```

| Source | What to try |
|---|---|
| [StreamingStyleReport](StreamingStyleReport.java) | Single-use Java stream, automatic rollover, generated months, grouped styles and conditional text |
| [SharedStyleReport](SharedStyleReport.java) | Reuse [ReportStyles](ReportStyles.java) in XLSX and XLSB, with mixed fonts and physical widths |
| [ComponentReport](ComponentReport.java) | A reusable title, a multiline header, [INI defaults](global.ini), bounded width sampling and a conditional footer. Pass an argument to show the footer. |
| [QuickStart](QuickStart.java) | Typed details, dates, amounts and formula links |
| [HybridReport](HybridReport.java) | Summary, pagination and per-sheet setup |
| [CellReport](CellReport.java) | Per-cell formatting, links and cached formulas |
| [DropdownReport](DropdownReport.java) and [RulesReport](RulesReport.java) | Reusable choices, conditional formatting and dependencies |
| [ProtectedReport](ProtectedReport.java) | Supply test passwords via SHEETWEAVE_OPEN and SHEETWEAVE_EDIT |
| [ManagedExports](ManagedExports.java) | Adapt admission, cancellation and timed shutdown to an application-owned executor |
| [StreamingReport](StreamingReport.java) | Generated iterator, final count and optional delivery mode |

Keep cursors open until the write finishes. Use a separate job per request. HTTP streams may already contain bytes on error.
