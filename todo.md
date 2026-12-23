# Refactoring TODO

Planning only — implementation pending. Breaking API changes are acceptable before release. Java 8 compatibility is required. Do not implement general-purpose external Layout configuration (the narrow INI column-profile feature below is the sole exception), XML templates, SCSS, CSS selectors, or a replacement template language. Keep native document-format XML where required.

## P0 — Baseline and API
- [ ] Inventory all existing features and examples; capture a pre-refactor Git tag and functional/performance baselines before removing code.
- [ ] Draft representative new API examples first: simple, complex, dynamic and large documents.
- [ ] Adopt static factory functions, fluent typed components, ordinary Java method composition, lazy `each`, `when`, `fragment`, `style`, `derive`, `theme`, and `write` where appropriate. Avoid virtual DOM, hooks, diffing, custom scripting and unnecessary builders.
- [ ] Remove external XML/SCSS template parsing and obsolete dependencies, examples and documentation after feature parity is established. Preserve underlying format writers and useful implementations.
- [ ] Separate public API, component model, layout, rendering, format writer, resources and diagnostics. Keep internal implementation out of the public API.
- [ ] Immutable style definitions, property-level inheritance/composition, explicit false/reset, deterministic precedence, inline overrides, per-document style/resource deduplication and bounded caches. No mutable global rendering state.
- [ ] Java-defined themes, semantic design tokens, reusable styles and components; runtime theme objects may be supplied by callers. Keep dimensions in appropriate layout/component APIs, not generic style. No external layout importer/exporter/editor or external theme parser in this refactor.
- [ ] Keep project-specific engines independent; do not introduce WeaveCore until genuinely stable shared abstractions emerge.
- [ ] Define read-only render/measure contexts and lifecycle, including one-shot vs repeatable sources; prevent accidental double consumption. Support custom component composition without exposing unrestricted writer mutations.

## P0 — Cancellation and safe shutdown (implement early)
- [ ] Provide a per-generation, thread-safe CancellationToken/CancellationSource (Java 8), with cancel(), isCancellationRequested(), and throwIfCancellationRequested(). Accept a caller token via generation options or fluent API. No global cancellation flag.
- [ ] Make cancellation cooperative throughout source iteration, layout/measurement, rendering, encoding/compression, finalization and file copy. Check before starting and between bounded work units; tune check frequency using benchmarks and latency tests. Honor thread interruption without clearing it inadvertently. Never use Thread.stop().
- [ ] Throw a documented GenerationCancelledException (e.g. extends CancellationException); distinguish cancellation from I/O or rendering failure. Define race semantics for completion vs cancellation and guarantee exactly one terminal state. Cancel is idempotent.
- [ ] Always release owned resources and delete temporary files on cancellation/failure; close owned cursors/sources where ownership is explicit. Never close caller-owned streams by default. Avoid completing a huge archive or PDF merely to make a cancelled output valid; ensure abort cleanup does not trigger expensive normal finalization.
- [ ] Path output: stage to a temporary file in the target directory and publish only on successful completion (atomic move where supported; document fallback). Preserve existing destination on cancellation. OutputStream output: document that partially emitted bytes cannot be retracted and must be discarded; do not report success.
- [ ] Document blocking I/O, JDBC calls, user callbacks and native operations as limits of cooperative cancellation; support optional caller-provided cancellation/unblock hooks and timeouts. Do not promise immediate cancellation of arbitrary blocking operations or close resources from another thread unless explicitly supported.
- [ ] Provide progress and final statistics with throttled callbacks, clear terminal status, elapsed time, phase and counts; no per-cell logging. Cancellation must work even without a progress callback.
- [ ] Provide Java 8 executor integration examples: one task/token per export; register active jobs, reject new jobs during application shutdown, cancel active tasks, await bounded termination, unregister in finally. Integrate with the caller's existing lifecycle/task manager; no mandatory global registry, shutdown hook or application server dependency in the library.
- [ ] Test cancellation before start, mid-generation, during compression/finalization, concurrent cancellation, blocked source with supported unblock hook, exceptions, cleanup and unaffected parallel jobs. Measure cancel-request-to-worker-exit latency; target <= 1 second for ordinary nonblocking workloads, not a hard guarantee for blocked operations. Test graceful shutdown with a caller-defined deadline.

## P1 — Developer experience
- [ ] Provide simple method/lambda composition and documented extension interfaces; expose only safe context and drawing/rendering primitives.
- [ ] Add opt-in debug/diagnostics and throttled progress; report phase timings, output bytes where measurable, counts and resource/cache stats.
- [ ] Document output stream and data source ownership, cancellation semantics, errors, thread safety, reuse and limitations.
- [ ] Provide useful errors with component path and document position; avoid leaking sensitive cell/text content by default.

## P0 — Verification and release
- [ ] Unit, integration, independent format validation, visual/structural regression, concurrency, resource cleanup, failure and performance tests. Third-party readers may be test-only dependencies.
- [ ] Verify existing feature parity and compare output size, elapsed time, peak heap and GC against baseline; avoid performance regressions and premature optimization.
- [ ] Update all examples, English and Chinese documentation, API reference and AI guidance. Remove stale XML/SCSS instructions.
- [ ] Review package structure, dependency scope, public API and Java 8 compilation; commit in independently testable stages.

## SheetWeave-specific requirements (P0)
- [ ] Preserve Excel-specific grid model: workbook/sheet/row/cell plus table/dataTable. Provide convenient row(values) and explicit cell components, typed field extractors, stable field IDs and column settings close to field declarations; allow centralized Java keyed column widths and ranges to simplify 40+ column reports. Support optional INI column defaults as specified below; no general-purpose external Layout.
- [ ] Support fixed and bounded sampled auto column widths, default row heights, per-row height, wrap and clear unit semantics. Resolve overlapping table column width conflicts explicitly; do not claim independent widths on the same physical columns.
- [ ] Preserve formulas, formula and object hyperlinks, merged regions and borders, validation (reuse identical options and hidden/veryHidden source sheets as applicable), conditional formatting, sheet visibility/active sheet, freeze panes and filters; inventory remaining existing features.
- [ ] Lazy each/cursor/iterator and direct-write dataTable fast path: no full row/cell tree or collect(toList()). Bounded buffering for sampled widths; handle XML ordering with bounded memory or temporary storage. Preserve source ownership and single-pass behavior.
- [ ] Handle Excel row/column/style limits and multi-sheet rollover via documented policy. Deduplicate fonts/fills/borders/number formats/styles; avoid unbounded style or shared-string caches. Keep memory bounded or document limits for metadata, merge and hyperlink-heavy workloads.
- [ ] Cancellation checkpoints in row iteration, wide-row processing, source fetch boundaries, worksheet XML, temporary file copy, ZIP compression and workbook finalization. Explicit abort path must not finish writing remaining rows or ZIP entries unnecessarily. Test cancellation with 40+ columns and multi-million rows across sheets; verify heap/disk cleanup and no deploy-blocking export thread under ordinary nonblocking conditions.
- [ ] Provide deployment example for managed executor or application task manager: close admission, cancel all active exports, optionally cancel JDBC statement/close owned cursor via supported hook, await deadline; no forced JVM shutdown by library. Verify a cancelled export does not affect unrelated exports.
- [ ] Debug: column IDs, component ranges, width conflicts, row/cell/sheet counts and style statistics (no external layout export).
- [ ] Benchmark 10k, 100k, 1M and multi-million rows across sheets with representative 40+ columns; test fixed and sampled widths, style reuse and cancellation. Validate with independent XLSX reader and Excel/LibreOffice where available.

## P0 — External INI column defaults (ColumnProfile)

- [ ] Support ordinary UTF-8 `.ini` files using standard INI-style sections, comments and `key=value` assignments so common editors can provide INI syntax highlighting and basic syntax checking. Do not invent a custom file extension or full styling language. Library validation must still check SheetWeave-specific values.
- [ ] Support compact per-column comma-separated attributes: width, horizontal alignment, quoted Excel number format, wrap/nowrap, and optional explicit named attributes (e.g. width=35, align=left, format="0.00%"). Consider vertical alignment, hidden/visible, bold/explicit false, and bounded auto width as additional simple attributes; no arbitrary selectors, expressions or general-purpose style rules.
- [ ] Use an INI global section (e.g. [global]) and optional sheet-specific sections (e.g. [Details]); also allow unsectioned global entries if supported by the documented parser. Support blank lines and full-line INI comments. Parse quoted values correctly, including commas and escaped quotes; define duplicate/unknown attribute and invalid width errors with file and line number. Use Excel-native number formats (e.g. hh:mm:ss.000 for milliseconds), not Java date patterns. A date format affects numeric Excel date cells, not strings.
- [ ] Load multiple profiles in order, typically global.ini followed by report-local.ini. Later files override earlier files per explicitly specified property, not per whole rule. Within a file, sheet-specific rules override global rules. Missing properties never erase previously specified properties.
- [ ] **INI has lowest configurable precedence.** Explicit Java settings always win for each property, including explicit false/reset and fixed/auto width choices. Apply INI only when Java has not explicitly set that property; then fall back to library defaults/automatic behavior as applicable. Distinguish unspecified from explicit values in Java builders and styles; do not let internally injected defaults accidentally suppress INI. Document precedence across Java style layers.
- [ ] Match column headers by normalized full name: ignore case using Locale.ROOT and normalize whitespace (spaces, tabs, CR/LF and other supported whitespace). Default to collapsing runs of whitespace, including line breaks, to a single space and trimming; optionally support a mode removing all whitespace for matching headers such as OwnerName vs Owner Name. Do not use fuzzy matching. Detect normalization collisions and reject ambiguous rules rather than silently choosing a match. Preserve original header text for output. Optionally support exact stable field IDs (e.g. @ownerName) with documented precedence over header rules in the same scope.
- [ ] Column widths and visibility apply to physical worksheet columns; alignment, wrap and number format apply to body cells by default, not header/title cells. Detect conflicting physical-column widths as in the Java layout API. Unmatched global entries are normal, not errors; optional diagnostics may list unmatched rules.
- [ ] Resolve and merge profiles once before streaming table data; cache per-column resolved defaults and styles. Never parse or match header strings per cell. Loaded profiles are immutable, thread-safe and reusable across reports; caller controls reloading. No external Layout importer/exporter/editor or automatic file watcher.
- [ ] Add tests for 40+ columns, reordered columns, multi-line headers, case/whitespace normalization, ambiguity, multi-file and sheet-scoped property merging, Java overrides including explicit false, quoted formats, unused entries, and bounded memory/performance on million-row exports. Update English/Chinese docs, examples and AI guidance.

Illustrative global.ini:

```ini
[global]
Owner Name = 35, left
Created Date = 25, center, "dd-mmm-yyyy hh:mm:ss"
Description = 60, left, wrap
Risk Score = 12, right, "#,##0.00"
```

Illustrative report-local.ini:

```ini
[global]
Owner Name = 40

[Details]
Description = 80
```

Illustrative API (final naming subject to API review):

```java
workbook(
    sheet("Details",
        dataTable(records,
            field("Owner Name", Record::getOwnerName).width(45),
            field("Created Date", Record::getCreatedDate)
        )
    )
)
.columnProfiles(
    ColumnProfile.load("global.ini"),
    ColumnProfile.load("report-local.ini")
)
.write(outputStream);
```

Owner Name resolves to width 45 (Java), left alignment (INI); without explicit Java width it resolves to 40 (local INI). Created Date inherits global INI defaults. A displayed header containing a newline between Owner and Name matches Owner Name without changing its displayed text.
