# How SheetWeave writes a workbook

## Entry points and ownership

`SheetWeave.workbook(report)`, `Details.export` and template renders share `WorkbookExport`. It owns one job's options and dispatches to `ExcelFormat`. `WorkbookWriter` manages the package, metadata and a case-insensitive sheet index. `Sheet` owns the current row, widths, panes, merge frames and range-based features. The writer closes each sheet before opening another.

| Operation | Lifetime and failure behavior |
|---|---|
| `writeTo(OutputStream)` | Direct streaming by default. The caller owns the destination. Already delivered bytes cannot be withdrawn. |
| `writeTo(Path)` | Infer format from the suffix, generate a complete sibling file and move into place. If atomic replacement is unavailable, retry with regular replacement. |
| `build()` | Generate in memory and return bytes. |
| `stage()` | Return an owned `TempWorkbook`. The caller closes it after transfer. TEMP_FILE stream delivery performs both steps automatically. |
| `CompiledTemplate.appendTo` | Append sheets to an open writer, leaving its output settings and lifecycle with the caller. |

File-open encryption uses the same package renderer. Non-memory encryption stages encrypted segments before transfer. Editable cells, sheet protection and filters are worksheet settings independent of the file-open password.

## Template preparation and execution

A service can own one `TemplateCache` per layout. Its loader compiles on the first access under a per-handle lock. Warm reads use a volatile plan reference. Clearing the handle or changing debug mode drops that reference without modifying existing renders. Debug loads bypass storage. Keep bindings and cursors outside the loader. A fresh builder has its own resource stylesheet map so components using the same SCSS path share one parse during compilation.

The stylesheet resolver applies cell attributes after matching selectors, before descendants inherit font settings. Row bands preserve explicit cell backgrounds. The format writers encode indentation in the XLSX alignment element and the XLSB BrtXF indentation byte.

1. `TemplateXml` parses XML with the bundled XSD, external access disabled and namespace-aware lookup. Structural validation runs before reading bound data. The renderer uses local element names and namespace-qualified directive attributes.
2. `Stylesheet` parses nested rules and sorts them once by specificity. Stable sorting preserves source order for ties. `StyleNode` describes selector ancestry independently of Excel coordinates.
3. `TemplateRenderer` prepares blocks one sheet at a time. Static conditions run when preparing their block or row. A row with `sw:each` evaluates its condition against each input item. `TemplateCell` holds fixed spans, resolved style and a reader for typed values, mixed text or rich text. Only the selected branch of a choice reads model data.
4. `Expressions` parses property paths and comparisons once per use in the template. A Java `ClassValue` holds getter metadata per actual bean class. The cache contains neither DTO instances nor getter results. Map keys are checked separately so a null leaf stays distinct from a missing key.
5. Each loop has a private binding scope. The renderer overwrites the item and index entries as it advances. Object and primitive arrays are traversed without a full copy. An Iterable is opened once per loop. Do not bind the same one-shot cursor to multiple loops.

## Compiled components

`Components` reads prop metadata using the hardened parser, generates a component namespace schema and validates full definitions against both schemas. `TemplateRenderer` compiles each registered component once, rejecting cycles. A call evaluates bindings in its caller and builds a private prop scope. A slot re-enters the caller's scope. Each component resolves its own stylesheet.

`RowFlow.Plan` opens a fresh cursor per invocation. Preparation registers column widths before output. Java factories and table iterators open lazily. A sequence advances through one block at a time. A horizontal cursor asks each active lane for one output row from left to right, removes exhausted lanes, and returns the maximum requested height. `TablePlan` owns immutable instructions and creates independent placement and loop state for each invocation. Trailing rowspans keep their lane active. Java `RowBlock` uses the same scheduler. No rows are collected to measure component height.

## Fixed-column detail streams

`Details` lowers XML column definitions and Java getters to the same cursor. It registers widths before output, emits the header once, and reads each record directly. Fixed columns bypass span placement and loop scope maps. `RowBands` resolves the two palettes during plan construction. The cursor selects a style list once per visible body row. The general table path advances parity only on emitted data rows, independently of loop indices and neighboring lanes. Workbook style IDs remain local to each export.

`DetailPages` places a bounded iterator in front of the existing detail cursor. Opening a new page reuses the same layout and source. The limit counts only data rows. Checking for more input after a full page avoids trailing blank sheets. Each page independently applies settings, widths, validation and stripe parity. Arbitrary XML blocks remain on their declared sheet so merges and references stay predictable.

Fixed columns and repeated table rows use `SheetData.Prepared` per rendering and band. Style IDs are cached separately for ordinary values, dates, times and timestamps. Explicit `Cell` overrides, links and merged cells continue through the general path. A shared row loop resets height between output rows and preserves the maximum height across horizontal lanes.

## Grid and row lifetime

A sheet has one column grid. `ColumnWidths` converts raw units, display characters and pixels. `TableLayout` stores the exclusive end row of each occupied column. Both header width discovery and actual placement call the same span and overlap checks. Width discovery stops at the last static width declaration and never advances a cursor.

Every table starts at column A below the prior block. A hidden row consumes no space. A following block starts below all vertical spans. Conditional cells are excluded from the grammar to keep column positions stable.

The Java writer buffers the current row, allowing a header immediately after a title to supply widths before the first row flush. The sheet emits views and columns before sheetData. Active merged borders keep only the information needed to paint subsequent perimeter cells. Merge references and ignored error ranges remain until the worksheet closes.

## Package and styles

`SheetData` checks numeric precision and converts dates using the 1900 system with serial 60 reserved. `Styles` interns workbook-local fonts, fills, borders, formats and cell styles. Each writer emits its style table after the sheets, once all IDs are known.

`XlsxWriter` writes SpreadsheetML. Addresses are appended directly to the current row and copied to the encoder through a bounded character buffer. `CellXml` handles XML and literal Excel escapes, including inline strings and rich text.

`XlsbWriter` writes [MS-XLSB](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-xlsb/) binary parts. `Biff12` frames little-endian records. Each row has a header and one span per occupied block of 1,024 columns. Ordinary strings use BrtCellSt. Only rich text uses BrtCellIsst with a workbook-wide table keyed by encoded text and run offsets. Its memory cost grows with the number and size of distinct rich strings.

BrtWsDim precedes the sheet data and is optional. Small sheets fit in the first output buffer and include exact dimensions. When direct output needs to drain this buffer, it uses declared bounds if available and otherwise omits dimensions. Unencrypted Java and XML exports in MEMORY and TEMP_FILE modes can replay compressed data from `DeferredRows` to prepend exact bounds. Staging uses the configured directory and closes the scratch file with the sheet. No mode reopens the bound iterable.

The package follows [ECMA-376](https://ecma-international.org/publications-and-standards/standards/ecma-376/) Part 1 §18 and Part 2. Package relationships select the workbook and optional custom properties. Workbook relationships select sheets and styles. Content types identify the parts.

Tab visibility is stored in workbook order. Worksheet views mark only an explicitly selected tab so a later choice cannot leave two sheets selected in a forward-only stream. The final workbook view uses the first visible tab as its fallback. Both indexes include preceding hidden sheets.

## Conditional formatting and validation

Sheet-level rules store one rectangle and a trusted formula, independent of the number of rows. The template compiler resolves a standalone conditional class into background and font colors. Each render allocates fresh rules. At sheet close, the workbook deduplicates color pairs into differential styles. Declaration order determines conditional formatting priority. Formatting never changes lock bits. Selection restrictions belong to sheet protection.

Unconditional dropdowns can share one validation record. Dependent lists keep distinct origins and share workbook names for their source and one blank helper cell. The reference-returning IF selects between those names. Custom rules accept a true result. Both kinds use Stop alerts. Across rules, overlapping validation rectangles fail at sheet close. The sweep runs in O(n log n) time and O(n) space for n rectangles, without scanning cells. Keep validation targets disjoint when migrating older templates.

XLSX stores formula text without a leading equals sign. XLSB uses relative row and column offsets from the top-left target for rule references, preserving absolute axes. Cell formulas retain their original encoding. Test both the binary records and interactive behavior in the target reader. Re-exporting via another spreadsheet application can discard a dependent list.

## Verification

Run `mvn clean verify` and the [examples](../examples/README.md). Regression tests exercise one-pass sources, mixed Map and bean inputs, alias scoping, header placement, text escaping, data types, output modes and cleanup. For writer changes, compare the unzipped XML parts and inspect BIFF12 framing and payloads with the independent decoder in `WorkbookParts`. ZIP timestamps can differ between runs. Use a spreadsheet viewer for visual checks across platforms.

## Resource limits

Formula links are serialized with the cell. `NativeLinks` replays a compressed log to write sheet records and external relationships. Native links are limited to 65,530 per sheet. Reuse `Dropdown` rules over ranges. `DropdownLists` deduplicates option sources and writes a veryHidden sheet when references are required.

Heap use also depends on distinct styles, merges, rich strings, application data, driver buffering and concurrency. See the [benchmark and scale checks](../benchmarks/README.md) and [limits](../README.md#limits).
