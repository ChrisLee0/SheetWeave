# Java examples

Run from the checkout root on a JDK with Maven.

```sh
mvn clean verify
mkdir -p target/examples
javac -encoding UTF-8 -cp target/classes -d target/examples examples/*.java
export CLASSPATH=target/examples:target/classes
java -Xmx32m StreamingStyleReport 1000001 XLSX
java OfficeReport
java ThemeReport
java SharedStyleReport
java ComponentReport
java HybridReport
java -Xmx32m StreamingReport XLSX 1000001
java -Xmx32m StreamingReport XLSB 5000 TEMP_FILE
```

| Source | What to try |
|---|---|
| [OfficeReport](OfficeReport.java) | Open `target/office.xlsx` on Overview. Follow either page link. Expand the Net and Tax group, scroll past the title and filter Notes. |
| [ThemeReport](ThemeReport.java) | Workbook and sheet themes, named components, [report.ini](report.ini), visibility, diagnostics and measurement |
| [JdbcStreamingReport](JdbcStreamingReport.java) | Read a forward-only caller-owned query while keeping IDs as text |
| [StreamingStyleReport](StreamingStyleReport.java) | Single-use Java stream, automatic rollover, generated months, grouped styles and conditional text |
| [SharedStyleReport](SharedStyleReport.java) | Reuse [ReportStyles](ReportStyles.java) in XLSX and XLSB, with mixed fonts and physical widths |
| [ComponentReport](ComponentReport.java) | A reusable title, a multiline header, [INI defaults](global.ini), fixed widths and a conditional footer. Pass an argument to show the footer. |
| [QuickStart](QuickStart.java) | Typed details, dates, amounts and formula links |
| [HybridReport](HybridReport.java) | Summary, pagination and per-sheet setup |
| [CellReport](CellReport.java) | Per-cell formatting, links and cached formulas |
| [DropdownReport](DropdownReport.java) and [RulesReport](RulesReport.java) | Reusable choices, conditional formatting and dependencies |
| [ProtectedReport](ProtectedReport.java) | Supply test passwords via SHEETWEAVE_OPEN and SHEETWEAVE_EDIT |
| [ManagedExports](ManagedExports.java) | Adapt admission, cancellation and timed shutdown to an application-owned executor |
| [StreamingReport](StreamingReport.java) | Generated iterator, final count and optional delivery mode |

Keep cursors open until the write finishes. Use a separate job per request. HTTP streams may already contain bytes on error.

## Cancelling a blocked cursor

Submit `jobs.submit(check -> JdbcStreamingReport.write(query, path, check))` with a dedicated statement. Keep the connection and statement open through worker exit. The example closes the result set. Configure driver timeouts and streaming fetch settings before execution. On shutdown call `jobs.requestStop()`, dispatch supported `query.cancel()` calls on a separate control executor, then call `jobs.shutdown(5, TimeUnit.SECONDS)`. A false result means jobs are still active. Do not reuse a statement until the worker and cancellation operation have ended. Future cancellation alone cannot wake blocked I/O. Test real driver behavior before deployment.
