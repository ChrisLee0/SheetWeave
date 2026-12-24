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
