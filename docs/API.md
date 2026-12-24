# SheetWeave API

[中文](API.zh-CN.md) · [Runnable examples](../examples/README.md)

Use `import static io.github.chrislee0.sheetweave.SheetWeave.*;`. Create a new export per job. Builders and writers are confined to one thread. Immutable styles and profiles may be shared.

## Share styles across reports

Keep immutable constants in [ReportStyles.java](../examples/ReportStyles.java). Use `cell(value).style(BASE)` or `field("Name", String::toString).headerStyle(HEADER).style(BASE).width("35mm")`. [SharedStyleReport.java](../examples/SharedStyleReport.java) writes two independent files with these styles.

```java
public static final Style BASE = style().font("Arial").fontSize(11);
public static final Style HEADER = BASE.derive().bold().center()
    .background("#17365D").color("#FFFFFF");
```

Statically import `SheetWeave.style`. The optional `derive()` returns the immutable starting value. `derive(other)` overlays only specified properties. Use `bold()`, `italic()`, `wrap()` or the boolean overloads, plus `noWrap()`, `left()`, `center()` and `right()`. On Details, `headerStyle` covers all headings and `style` applies to the last declared body column. Create separate jobs for concurrent reports.

- `font("Arial")` refers to a font on the reader's machine. Combine fonts with `RichText.create().append("Name", BASE).append("姓名", BASE.font("Microsoft YaHei"))`. Only font properties apply to each run. Excel files do not embed these fonts or store a fallback list.
- `fontSize(11)` uses points. `fontSize("14px")` accepts pt, px, mm, cm, in and pc. One inch equals 72 pt, 96 px or 6 pc. Both XLSX and XLSB round to the nearest 1/20 pt within 1–409 pt.
- Fixed widths accept bare numbers or ch for displayed characters, raw for file units and the absolute units above. Physical widths approximate the nearest pixel at Calibri 11 and 96 dpi, within 1–1785 pixels. Use Field, Header.of, Details.column, SheetSpec.width/widths or `Sheet.width("12ch","2in")`. Auto width bounds remain character counts.
- An INI entry such as `Owner = 35mm, font=Arial, font-size=10.5pt, left` supports per-property Java overrides.

## Composition

| Call | Contract |
|---|---|
| `workbook(sheet(...), ...)` | Ordered sheets. Use `workbook(book -> ...)` for direct writer access and custom summaries. |
| `sheet(name, RowBlock...)` | One shared grid. Chain `freeze(columns, rows)`, `filter(oneBasedHeader)`, `active()`, `visibility(...)`, `defaultHeight(points)` and `configure(s -> ...)` before writing. |
| `row(values...)`, `cell(value).span(cols, rows)` | One physical row. A span reserves occupied coordinates. A merged cell's border is drawn on the perimeter. Use `row(...).height(points)` for 1–409 pt. |
| `table(...)`, `fragment(...)`, `each(source, x -> row(...))`, `when(show, () -> row(...))` | A table has a local span grid. A fragment shares the current grid. Each advances lazily. A false branch never calls its supplier. Declare widths before the sheet begins. |
| `RowBlock.horizontal(gap, RowBlock.lane(width, blocks...), ...)` | One physical row per active lane, with the tallest requested row height. Gap and lane width count columns. |
| `dataTable(source, field(...), ...)` | Fixed schema and typed functions. Accepts Iterable or a single-use Iterator. Header plus body without automatic splitting. Return a Cell for per-value overrides. |
| `pagedSheet(name, rowsPerSheet, iterable, fields...)` | Reuses one iterator. Appends a page suffix and repeats setup. No trailing blank sheet at an exact boundary. Empty input writes a header. |
| `Details.create()` | Fluent alternative for bands, borders, dropdowns and header colors. `export` and `book.details` paginate. `sheet.details` stays on the current sheet. |

Use unique `field(...).id("owner")` for stable identity. A field width uses displayed characters. `autoWidth(sampleRows,min,max)` estimates from the header and first values before output. It counts non-Latin code units approximately and ignores number-format rendering. At most 10,000 sampled rows and 250,000 sampled cells per table. Sampling opens the source during layout and retains extracted values, so return stable values. Fixed layouts open on demand. Use `sheet(...).width("owner",35)` for ID overrides or `.widths(1,4,18)` for a physical range. Explicit physical widths must agree across tables. Direct `Sheet.widthPixels` and `widthRaw` use pixels and file units. Character widths round up under Calibri 11 at 96 dpi, subject to the Excel raw limit of 255.

## INI defaults

```ini
[global]
Owner Name = 35, left
Created Date = 25, center, "dd-mmm-yyyy hh:mm:ss.000"
Description = width=60, align=left, wrap=true, bold=false
Risk Score = 12, right, format="#,##0.00"
[Details]
@owner = 40
Description = 80, nowrap
```

Load UTF-8 paths with `columnProfiles(ColumnProfile.load("global.ini"), ColumnProfile.load("local.ini"))`. Unsectioned keys are global. Blank lines and full-line # or semicolon comments are allowed. Use doubled quotes or backslash-escaped quotes inside a quoted format. Named vertical alignment accepts top, middle or bottom. Unknown properties, duplicates, malformed quotes and invalid widths fail with path and line. No automatic reload.

Header keys match the entire title after Locale.ROOT case folding and whitespace collapse, including tabs and newlines. Use `ColumnProfile.load(path, ColumnProfile.Whitespace.REMOVE)` to remove whitespace entirely. The visible header stays intact. A matching rule cannot bind two indistinguishable headers. Unused rules are fine. Sheet names are case insensitive. Exact @IDs override title properties in the same section. The physical page name includes any page suffix.

Each property resolves in order, with later settings winning. Within one profile global precedes sheet, then the next file overlays both. Java theme, field and inline cell follow, including explicit false, General format and auto width. A Java sheet range suppresses INI width. Java ID width overrides a field width. Width affects the physical column. Body alignment, bold, wrapping and Excel formats leave headings unchanged. A display code does not parse a string into a date.

## Typed output and rules

- Define immutable styles with `style().color("navy").bold(true)` and `base.derive(style().bold(false))`. Apply a default with `workbook(...).theme(base)` to table bodies. Use `Cell.attribute` for individual supported properties. Headers default to bold.
- Plain strings stay literal. Preserve identifiers longer than 15 significant digits as text. Dates use Excel's 1900 system. Use `Cell.formula(expression,cached)` for trusted expressions, `Cell.formulaLink` for a formula or `Cell.nativeLink` for a relationship. XLSB supports a subset of formula syntax. See [cells](../examples/CellReport.java).
- `Dropdown.of(...).shared()` can share a veryHidden options sheet. `enabledWhen`, `validation` and `conditionalFormat` provide [dependent inputs](../examples/RulesReport.java) without macros. Validation ranges must be disjoint. Formatting does not change cell locks.
- File-open encryption uses `encrypt(password)`. Sheet protection controls editing only. Keep secrets out of metadata. See [protection](../examples/ProtectedReport.java). One visible sheet is required. Only a visible sheet can be active.

## Delivery and shutdown

`write(path)` or `write(stream)` returns ExportStats. `writeTo` is the void form. `progress(p -> ...)` receives throttled row updates and finalization. Counts include headers. Bytes count the compressed workbook before optional encryption. The report is successful only after write returns. Exceptions propagate. The library checks only the supplied `cancellationCheck(Runnable)` during iteration, encoding, compression and transfer. A thrown unchecked exception stops the job. The caller controls flags, interruption, deadlines and any supported JDBC unblock operation. Blocking I/O and callbacks may delay exit. See [managed shutdown](../examples/ManagedExports.java).

A path uses a sibling stage, then atomic replacement when supported with a regular move fallback. The last checkpoint precedes publication. A caller stream stays open and partial bytes must be discarded. STREAMING writes directly, TEMP_FILE stages before transfer, MEMORY stores the package. Close `stage()` results. For large XLSB streams requiring dimensions, specify `usedRange` or TEMP_FILE. Direct unknown-length XLSB can omit BrtWsDim, which pyxlsb and Calamine may require. Unencrypted XLSB path writes spool compressed rows for exact dimensions. Encryption stages encrypted segments.

## Limits

1,048,576 rows including headings and 16,384 columns per worksheet. Text is limited to 32,767 UTF-16 units. Limits include 10,000 styles, 512 fonts, 200 custom formats, 100,000 merges and 65,530 native links per sheet where applicable. Reuse styles and range rules. XLSB distinct rich strings are kept per workbook. The streaming guarantee excludes retained metadata and caller data.
