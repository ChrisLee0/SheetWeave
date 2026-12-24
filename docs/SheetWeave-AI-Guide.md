# Writing SheetWeave code

Use the [current API](API.md) and compile against this checkout. The artifact stays at a snapshot version. Use Java 8 and static imports from `io.github.chrislee0.sheetweave.SheetWeave`.

1. Express a report as functions returning SheetSpec and RowBlock. Use [ComponentReport](../examples/ComponentReport.java) as the first example. Use row, cell, table, fragment and when for structured content.
2. For large sources, pass an Iterable, Iterator or Stream to pagedSheet or use a typed Details layout. Use method references or explicit lambda argument types. Each source is consumed once. Never collect rows to infer widths or totals. Use fixed widths and avoid sampling on large exports. Use [HybridReport](../examples/HybridReport.java) for custom summaries.
3. Only column defaults use external INI. Load global before local. Preserve explicit Java false and format overrides. Keep physical widths consistent within each sheet. A native Excel format applies to a typed value.
4. Trusted calculations use Cell.formula. External values remain literal. Prefer range validation over per-row rules. Restrict editable fields through sheet protection. Keep file-open passwords separate.
5. Supply only a Runnable via cancellationCheck. Callers own interruption, state and thrown exceptions. Run exports on a managed executor, bound shutdown and never close a caller's stream. See [ManagedExports](../examples/ManagedExports.java).
6. Write paths or streams for large jobs. Test XLSX and XLSB independently, including empty input, exact boundaries, cancellation, staging cleanup and reader compatibility. Large direct XLSB streams may need declared dimensions.

## Share styles across reports

Keep immutable constants in [ReportStyles.java](../examples/ReportStyles.java). Use `cell(value).style(BASE)` or `field("Name", String::toString).headerStyle(HEADER).style(BASE).width("35mm")`. [SharedStyleReport.java](../examples/SharedStyleReport.java) writes two independent files with these styles.

Use static final Style constants. Derivation is immutable. Use rich text for multiple fonts within a cell. Keep unit conversions in fixed declarations or INI, outside the row loop. See [units](API.md#share-styles-across-reports).

## Large styled exports

Follow [StreamingStyleReport](../examples/StreamingStyleReport.java). Prefer grouped fields for shared widths and static styles. Use typed lambdas for generated month columns. Return immutable style constants from styleBy and styleWhen. These callbacks select a style at export time. Avoid allocating a Cell for a color change. Compose once outside the row loop. Use columnStyle with stable IDs when the order can change. Paged INI sections inherit the logical sheet before explicit physical-page overrides.

Consume sources once. Keep the transaction open and close the source in caller code. Pass a real OutputStream to write for default streaming. Never use build for a large report. Test cancellation, empty input, exact boundaries and output ownership.

## Layout and review

Start with XLSX. Open representative workbooks in an office application and inspect widths, visible content, merged titles, formats, filters and page boundaries. Use [ThemeReport](../examples/ThemeReport.java) for named styles and components. Use pageHeader and pageFooter for repeated worksheet rows. Account for title rows when freezing and filtering. Hide columns only for presentation. Omit restricted data with whenField. INI auto widths buffer a bounded prefix per page.

Use debug for component ranges, field positions and unused rules. Avoid logging sensitive identifiers. Use measure for indicative phase timings, JVM heap samples and cache counters. See [JdbcStreamingReport](../examples/JdbcStreamingReport.java) for driver ownership.

## Reviewing XLSX reports

Follow [OfficeReport.java](../examples/OfficeReport.java). Prefer explicit column widths, `sampleMemoryLimitMB(0)` for fixed schemas, and a real destination stream or path. Apply typed row rules before general sheet settings. Use `columns("net","tax")` for stable IDs and `columns(2,5)` for physical positions. Use `freezeHeader().autoFilter()` for generated headings and explicit coordinates for manual grids. Use autoHeight only for wrapped text that needs it. Keep restricted fields out of the file. Grouping and hiding only change presentation. An optional contentsSheet links all visible pages. Test the view in an office application. Focus, tab colors and grouping target XLSX.
