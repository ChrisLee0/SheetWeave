# Refactor status

Baseline [88a4eab](https://github.com/Doc-Weave-Kit/SheetWeave/commit/88a4eaba1eea2fa6d88c28afad52295fb067d1c7) retains the original checklist and implementation. The requested cancellation API supersedes the earlier token proposal.

## Implemented

- [x] Java component factories, typed field plans, nested spans, lanes, bounded sampled widths, stable IDs, explicit ranges, typed cells, conditional and lazy iteration, repeat headers and rollover.
- [x] Remove external templates, stylesheet parser, schema and caches. Keep independent Java 8 encoders, formulas, links, merges, rules, tabs, protection and encryption.
- [x] UTF-8 profiles with scope, ID matching, whitespace modes, validation and per-property precedence. Immutable styles and reusable profiles.
- [x] Runnable checkpoints, abort cleanup, staged publication, throttled progress, counts, managed shutdown example and cancellation regression tests.
- [x] [English](docs/API.md), [Chinese](docs/API.zh-CN.md), [AI guide](docs/SheetWeave-AI-Guide.md), [examples](examples/README.md) and [measurements](benchmarks/README.md). JDK 8, JUnit, openpyxl, Calamine and staged XLSB with pyxlsb exercised.

## Remaining verification and enhancements

- [x] Workbook and sheet themes, named roles, conditional fields, custom components, repeated page rows, read-only layout context and independent filter bounds.
- [x] Component and field diagnostics, unused profile rules, sampled JVM heap by phase, phase timings and style cache counts.
- [x] Java and INI visibility and bounded width sampling. XLSX headings with explicit newlines wrap automatically.
- [x] Rendered representative XLSX workbooks with headless LibreOffice Calc, including multiline headings, repeated page titles and footers, numeric formatting, merged titles and hidden columns. Smoke-tested XLSB rendering.
- [x] Simulated a blocked JDBC read, separate driver cancellation, queued work and timeout handling. See [ShutdownBenchmark](benchmarks/ShutdownBenchmark.java).
- [ ] Interactive checks in desktop Excel, prioritizing XLSX. Check repair prompts, scrolling with frozen panes, filtering, print preview and reopening saved reports.
- [ ] Production JDBC unblock and deployment latency measurements with realistic cursor and network delays. The library never owns cancellation state or forces worker termination.

## Streaming and style API follow-up

- [x] Multi-style composition, row and table scopes, grouped and generated fields, per-ID and range styles, conditional field styling and single-side borders.
- [x] Single-use Iterator and Stream paging, bounded style caching, logical INI section inheritance and resource counts. See [the streaming example](examples/StreamingStyleReport.java).

## Office-facing XLSX work

- [x] Fixed-width column selections, row-level rules, alternate bands, dynamic freeze and filter placement, wrapped text height and linked contents.
- [x] XLSX grouping, collapse, tab colors, selection and zoom. Verified the example through LibreOffice rendering and XLSX round-trip inspection.
- [x] Compression controls, optional sampling guard, incremental cache eviction, smaller inline cells, 12 million synthetic rows and three concurrent exports. See [measurements](benchmarks/README.md).

## P0 — native Excel conditional formatting and structured tables (2026-12-24)

Scope: implement the five highest-recommended features from the competitor review. Prioritize XLSX, preserve Java 8/JDK-only and the existing declarative component API, and do not change default ordinary-table behavior. Audit existing source and tests first: `conditionalFormat(range).when(formula).background(...)` is already documented and demonstrated in RulesReport; extend missing capabilities rather than duplicate APIs. XLSB parity is a separate follow-up: explicitly document or reject unsupported options, never silently lose rules.

- [ ] Native numeric conditional formatting: typed cell-value comparisons (equal/not equal, greater/less, inclusive comparisons, between/not between); reusable differential styles (font/fill/border/number format as supported). Validate operands/ranges and deduplicate DXF records. Support field-ID/column/table-body scopes resolved to physical ranges, without evaluating every record.
- [ ] Native formula conditional formatting: complete and verify the existing formula rule API, including absolute/relative references, row-level ranges, multiple rules, deterministic priority and optional stop-if-true. Excel evaluates expressions after edits; do not translate arbitrary Java lambdas into Excel formulas or introduce a formula evaluation engine. Preserve existing conditional Java styles as a separate generation-time mechanism.
- [ ] Native data bars: configurable color, show-value option and explicit numeric/min/max/percent/percentile thresholds where supported. Start with interoperable standard OOXML rules; advanced extensions only if necessary and tested. One range rule, not one object per cell.
- [ ] Native two- and three-color scales: configurable ordered thresholds and colors; verify correct OOXML values and validation. Apply to contiguous ranges or resolved per-sheet data columns without scanning the dataset.
- [ ] Opt-in native Excel structured tables (Ctrl+T), e.g. `dataTable(...).excelTable("Vulnerabilities")` (illustrative API): independent workbook-wide unique IDs/names, single nonempty unique header row, contiguous rectangular ranges, table-style presets/stripe flags and table-owned AutoFilter. Validate name rules case-insensitively, conflicts, overlaps and incompatible merged/multi-level headers; do not silently rewrite headers. Define empty-table behavior and reject unsupported layouts before publication. Support repeated physical sheets by creating independently named tables and counting actual header/body rows. Reserve any optional totals row in the physical row budget; advanced totals/structured-formula convenience APIs and icon sets are not required in this iteration. Preserve raw formula support where compatible.

### Required streaming design and acceptance criteria

- [ ] Maintain one-pass consumption of Iterable/Iterator/Stream, including unknown row count and caller-owned non-seekable OutputStream. Assign table IDs and relationship IDs before/while writing; track start/end coordinates and column metadata only. Finish sheetData, then emit worksheet conditionalFormatting/tableParts in schema order, then emit table parts (`xl/tables/tableN.xml`), sheet relationships and content types at the appropriate ZIP stage. ZIP part ordering must not require rereading emitted bytes, buffering all rows, or pre-counting the source. Resolve range metadata at sheet rollover/finalization; retain O(rule/table metadata + columns), not O(rows), beyond existing encoder state.
- [ ] Validate table filters versus sheet-level filters, worksheet protection behavior, style precedence and rollover with actual worksheet row limits (including headers, optional totals and other rows). Keep ordinary dataTable/pagedSheet unchanged unless explicitly opted in. Do not implement automatic column width or printing optimization as part of this task.
- [ ] Add tests for zero/one/many records, 1M+ rows across sheets, single-use sources, bounded memory, invalid and overlapping ranges, multiple tables/rules, table names across rollover, DXF deduplication, formula escaping, cancellation/failure cleanup, path and OutputStream publication. Compare peak heap, elapsed time and file size with and without features; no row-proportional metadata growth. Verify OOXML relationships and rule order, openpyxl/LibreOffice where available and desktop Excel (no repair prompt, edit-driven recalculation, table filter/extension). Document that Excel client rendering/calculation may incur additional cost even with a low-overhead writer. Update English/Chinese API, AI guide and examples. Commit coherent tested increments and remove completed TODO items only after verification.
