# How SheetWeave writes a workbook

## Entry points and ownership

The Java row API and the XML template API both write through `XlsxWriter.Sheet`. A writer owns its workbook, ZIP entries, style IDs and sheet state. Its caller owns the destination stream. Closing the writer completes the package and leaves the destination open.

- `SheetWeave.writeTo` selects a destination. MEMORY stages compressed bytes in a buffer and transfers them directly to the caller. STREAMING writes through to the caller. TEMP_FILE generates a compressed temporary file and copies it after success.
- `build()` always returns a byte array. `stage()` returns a closeable `TempWorkbook` so generation can finish before a slow download starts.
- An application must discard partial output on failure. Streaming has no rollback for bytes already sent.

## Template preparation and execution

1. `SheetWeave` parses XML with the bundled XSD, external access disabled and namespace-aware lookup. Structural validation runs before reading bound data. The renderer uses local element names and namespace-qualified directive attributes.
2. `Stylesheet` parses nested rules and sorts them once by specificity. Stable sorting preserves source order for ties. `StyleNode` describes selector ancestry independently of Excel coordinates.
3. `TemplateRenderer` prepares blocks one sheet at a time. Static conditions run when preparing their block or row. A row with `sw:each` evaluates its condition against each input item. `TemplateCell` holds fixed spans, resolved style and a reader for typed values, mixed text or rich text. Only the selected branch of a choice reads model data.
4. `Expressions` parses property paths and comparisons once per use in the template. A Java `ClassValue` holds getter metadata per actual bean class. The cache contains neither DTO instances nor getter results. Map keys are checked separately so a null leaf stays distinct from a missing key.
5. Each loop has a private binding scope. The renderer overwrites the item and index entries as it advances. Object and primitive arrays are traversed without a full copy. An Iterable is opened once per loop. Do not bind the same one-shot cursor to multiple loops.

## Grid and row lifetime

A sheet has one column grid. `ColumnWidths` converts raw units, display characters and pixels. `TableLayout` stores the exclusive end row of each occupied column. Both header width discovery and actual placement call the same span and overlap checks. Width discovery stops at the last static width declaration and never advances a cursor.

Every table starts at column A below the prior block. A hidden row consumes no space. A following block starts below all vertical spans. Conditional cells are excluded from the grammar to keep column positions stable.

The Java writer buffers the current row, allowing a header immediately after a title to supply widths before the first row flush. The sheet emits views and columns before sheetData. Active merged borders keep only the information needed to paint subsequent perimeter cells. Merge references and ignored error ranges remain until the worksheet closes.

## Package and styles

`CellXml` serializes values, handles XML and literal Excel escapes, and converts dates using the 1900 system with serial 60 reserved. Inline strings and rich text avoid a global string dictionary. `Styles` interns workbook-local fonts, fills, borders, formats and cell styles. It writes styles.xml after the sheets, once all IDs are known.

The package follows [ECMA-376](https://ecma-international.org/publications-and-standards/standards/ecma-376/) Part 1 §18 and Part 2. Package relationships select the workbook and optional custom properties. Workbook relationships select sheets and styles. Content types identify the parts.

## Verification

Run `mvn clean verify` and the [examples](../examples/README.md). Regression tests exercise one-pass sources, mixed Map and bean inputs, alias scoping, header placement, text escaping, data types, output modes and cleanup. For writer changes, compare the contents of the unzipped XML parts. ZIP timestamps can differ between runs. Use a spreadsheet viewer for visual checks across platforms.

## Future work

Potential extensions include named themes, conditional class binding, layout diagnostics, side-by-side regions, automatic sheet rotation, grouping, formulas, print settings and images. See the [README](../README.md) for current limits.
