# How SheetWeave writes a workbook

## Entry points and ownership

`SheetWeave.workbook(report)`, `Details.export` and functional components share `WorkbookExport`. It owns one job's options and dispatches to `ExcelFormat`. `WorkbookWriter` manages the package, metadata and a case-insensitive sheet index. `Sheet` owns the current row, widths, panes, merge frames and range-based features. The writer closes each sheet before opening another.

| Operation | Lifetime and failure behavior |
|---|---|
| `writeTo(OutputStream)` | Direct streaming by default. The caller owns the destination. Already delivered bytes cannot be withdrawn. |
| `writeTo(Path)` | Infer format from the suffix, generate a complete sibling file and move into place. If atomic replacement is unavailable, retry with regular replacement. |
| `build()` | Generate in memory and return bytes. |
| `stage()` | Return an owned `TempWorkbook`. The caller closes it after transfer. TEMP_FILE stream delivery performs both steps automatically. |

## Components and layout

SheetWeave creates sheet definitions and row plans. Each invocation opens a lane with a TableLayout and a fresh cursor. A sequence advances children in order. A horizontal group pulls one row from each active lane and uses their maximum height. A table drains trailing row spans before the following block. Each maps one record at a time.

Details snapshots Java column declarations and resolves the ordered profiles once per table, including sheet scope and exact field IDs. It caches prepared odd and even styles per column. A bounded width sample queues extracted values for replay before normal direct writes. DetailPages exposes views of a single iterator and starts the next sheet only when data remains.

WorkbookExport installs job-local options. Errors abort the active sheet and release the ZIP deflater without completing remaining entries. The path publisher runs only after a final checkpoint. Internal WriterFailure wraps checked IO from encoding so user exceptions keep their identity.

## Grid and row lifetime

A sheet has one column grid. `ColumnWidths` converts raw units, display characters and pixels. `TableLayout` stores the exclusive end row of each occupied column. Cells check overlap and bounds before placement. Widths on physical columns must agree.

Every table starts at column A below the prior block. A false conditional consumes no space. A following block starts below all vertical spans. Compose complete rows when columns are conditional.

The Java writer buffers the current row, allowing a header immediately after a title to supply widths before the first row flush. The sheet emits views and columns before sheetData. Active merged borders keep only the information needed to paint subsequent perimeter cells. Merge references and ignored error ranges remain until the worksheet closes.

## Package and styles

`SheetData` checks numeric precision and converts dates using the 1900 system with serial 60 reserved. `Styles` interns workbook-local fonts, fills, borders, formats and cell styles. Each writer emits its style table after the sheets, once all IDs are known.

`XlsxWriter` writes SpreadsheetML. Addresses are appended directly to the current row and copied to the encoder through a bounded character buffer. `CellXml` handles XML and literal Excel escapes, including inline strings and rich text.

`XlsbWriter` writes [MS-XLSB](https://learn.microsoft.com/en-us/openspecs/office_file_formats/ms-xlsb/) binary parts. `Biff12` frames little-endian records. Each row has a header and one span per occupied block of 1,024 columns. Ordinary strings use BrtCellSt. Only rich text uses BrtCellIsst with a workbook-wide table keyed by encoded text and run offsets. Its memory cost grows with the number and size of distinct rich strings.

BrtWsDim precedes the sheet data and is optional. Small sheets fit in the first output buffer and include exact dimensions. When direct output needs to drain this buffer, it uses declared bounds if available and otherwise omits dimensions. Unencrypted exports in MEMORY and TEMP_FILE modes can replay compressed data from `DeferredRows` to prepend exact bounds. Staging uses the configured directory and closes the scratch file with the sheet. No mode reopens the bound iterable.

The package follows [ECMA-376](https://ecma-international.org/publications-and-standards/standards/ecma-376/) Part 1 §18 and Part 2. Package relationships select the workbook and optional custom properties. Workbook relationships select sheets and styles. Content types identify the parts.

Tab visibility is stored in workbook order. Worksheet views mark only an explicitly selected tab so a later choice cannot leave two sheets selected in a forward-only stream. The final workbook view uses the first visible tab as its fallback. Both indexes include preceding hidden sheets.

## Conditional formatting and validation

Sheet-level rules store one rectangle and a trusted formula, independent of the number of rows. Each render allocates fresh rules. At sheet close, the workbook deduplicates color pairs into differential styles. Declaration order determines conditional formatting priority. Formatting never changes lock bits. Selection restrictions belong to sheet protection.

Unconditional dropdowns can share one validation record. Dependent lists keep distinct origins and share workbook names for their source and one blank helper cell. The reference-returning IF selects between those names. Custom rules accept a true result. Both kinds use Stop alerts. Across rules, overlapping validation rectangles fail at sheet close. The sweep runs in O(n log n) time and O(n) space for n rectangles, without scanning cells. Keep validation targets disjoint when composing reports.

XLSX stores formula text without a leading equals sign. XLSB uses relative row and column offsets from the top-left target for rule references, preserving absolute axes. Cell formulas retain their original encoding. Test both the binary records and interactive behavior in the target reader. Re-exporting via another spreadsheet application can discard a dependent list.

## Verification

Run `mvn clean verify` and the [examples](../examples/README.md). Regression tests exercise one-pass sources, typed getters, INI precedence, header placement, text escaping, data types, output modes and cleanup. For writer changes, compare the unzipped XML parts and inspect BIFF12 framing and payloads with the independent decoder in `WorkbookParts`. ZIP timestamps can differ between runs. Use a spreadsheet viewer for visual checks across platforms.

## Resource limits

Formula links are serialized with the cell. `NativeLinks` replays a compressed log to write sheet records and external relationships. Native links are limited to 65,530 per sheet. Reuse `Dropdown` rules over ranges. `DropdownLists` deduplicates option sources and writes a veryHidden sheet when references are required.

Heap use also depends on distinct styles, merges, rich strings, application data, driver buffering and concurrency. See the [benchmark and scale checks](../benchmarks/README.md) and [limits](API.md#limits).

## Unit normalization

Lengths converts absolute units. ColumnWidths resolves each fixed width before streaming. Styles normalizes fractional font sizes to twips so SpreadsheetML point values and BIFF12 font records agree. Rich text uses the same font conversion.

## Scoped styles in a single pass

FieldSpec expands either a field or a group before source iteration. A styled RowBlock passes scope to a lane sharing the existing placement grid. Each table resolves INI by logical and physical sheet names and prepares column styles for odd and even rows. Sampled rows retain their extracted values and, when needed, style choices so callbacks run once.

SheetData.Prepared holds style IDs by value kind. A sheet-local StyleCache uses the prepared base and immutable overlay identities as keys and holds at most 2,048 combinations. A second-chance queue evicts one cold entry when full. Hits mark entries for reuse without constructing lookup keys. Evicting an overlay leaves workbook style records intact. One-off style objects lose this optimization. Reuse named styles and keep the number of distinct final property sets bounded. The standard detail path takes raw values. Inline Cell objects retain style references and reuse prepared combinations for non-link data cells. Merged cells and native links keep the full rendering path.

## Per-export state and observability

Theme resolution overlays immutable workbook and sheet values before opening blocks. Each occurrence receives a read-only RenderContext. Page decorations share the layout pass so column widths and visibility are known before the first write. Inferred filters measure only the body. One sheet owns physical column visibility. Both encoders receive the same hidden set.

A RenderTrace belongs to one writer. It tracks matched rule identities and the bounds of active named cursors. No cell history is retained. ExportMetrics records phase transitions and infrequent JVM heap samples on the writer thread. Neither feature starts a thread or stores state in a profile.

## Reading features in a single pass

The first detail cursor publishes its physical header position before writing heading cells. Smart freezing delays the worksheet view until that signal, retaining only a bounded encoded title prefix. The filter ends at the last row consumed by that cursor. Neither operation reevaluates a title component or reopens the input. XLSX outline levels use a sparse map of range boundaries. Row measurement is opt-in and inspects wrapped text on the current row only.

Row selectors populate a cursor-local list of matching layers once per record. Each field overlays those layers on its odd or even prepared base before applying field rules. Inline cells store optional roles and native targets in lazily allocated metadata. A contents tab is appended after visible report sheets and before validation helpers. It needs only the workbook's existing list of tab names and visibility.
