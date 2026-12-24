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
| `dataTable(source, field(...), ...)` | Fixed schema and typed functions. Accepts Iterable, Iterator or Stream. Header plus body without automatic splitting. Return a Cell for per-value overrides. |
| `pagedSheet(name, rowsPerSheet, iterable, fields...)` | Reuses one iterator. Appends a page suffix and repeats setup. No trailing blank sheet at an exact boundary. Empty input writes a header. |
| `Details.create()` | Fluent alternative for bands, borders, dropdowns and header colors. `export` and `book.details` paginate. `sheet.details` stays on the current sheet. |

Use unique `field(...).id("owner")` for stable identity. A field width uses displayed characters. `autoWidth(sampleRows,min,max)` estimates from the header and first values before output. It counts non-Latin code units approximately and ignores number-format rendering. At most 10,000 sampled rows and 250,000 sampled cells per table. Sampling opens the source during layout and retains extracted values, so return stable values. Fixed layouts open on demand. Use `sheet(...).width("owner",35)` for ID overrides or `.widths(1,4,18)` for a physical range. Without a physical override, tables sharing a column must agree on its width. Direct `Sheet.widthPixels` and `widthRaw` use pixels and file units. Character widths round up under Calibri 11 at 96 dpi, subject to the Excel raw limit of 255.

## Stream styled tables

Pass an open `Iterable<T>`, `Iterator<T>` or Java 8 `Stream<T>` to `pagedSheet`. The example uses the constants above and a caller-owned OutputStream. `write(outputStream)` defaults to STREAMING. The writer consumes records once and repeats the header after the data row limit. Use `dataTable` for one sheet. See [StreamingStyleReport.java](../examples/StreamingStyleReport.java) for generated month columns and both encoders.

```java
Style warning = style().bold().color("#AF2031");
Style amount = compose(style().decimal(2), style().right());
try (java.util.stream.Stream<Integer> source =
         java.util.stream.IntStream.range(0, 1_000_001).boxed()) {
    ExportStats stats = workbook(pagedSheet("Details", 1_000_000, source,
        field("ID", Integer::intValue).id("id").width(14),
        fields(
            field("Net", (Integer n) -> n % 100),
            field("Tax", (Integer n) -> n % 8).styleWhen(n -> n % 7 == 0, warning)
        ).width("32mm").style(amount))
        .headerStyle(HEADER).bodyStyle(BASE)
        .columnStyle("id", style().center()).freeze(1, 1))
        .write(outputStream);
}
```

### Source and destination ownership

- Fixed layouts pull rows on demand. Auto widths retain a bounded sample. Iterators and streams are single use. Close your source, database cursor and destination after the write, including on failure. Keep a MyBatis Cursor and its session open for the whole write.
- Direct output can be partial after failure or cancellation. Use `write(path)` for staged publication. Avoid `build()`, MEMORY, collecting a list or sorting an entire source for large exports. JDBC buffers and stateful stream operations can still retain input.
- `ExportStats` also reports `fonts`, `fills`, `borders` and `numberFormats`. The first three include built-ins. The last counts custom formats only. Rows include headings.

### Style scopes and ordering

- `compose(a,b)`, `a.derive(b,c)` and `cell(value).style(a,b)` overlay properties from left to right, including explicit false. Use `row(...).style(a,b)` or `table(...).bodyStyle(a)` for defaults. Inline cells win. Use `row(...).style(HEADER)` for a manual heading. `headerStyle` targets generated detail headers.
- `fields(a,b).width(18).style(BASE,MONEY).headerStyle(HEADER)` supplies defaults. Individual fixed and sampled widths win. Generate columns with `fields(months, m -> field(m.getName(), (Order r) -> r.amount(m)))`. Column metadata expands once. Empty groups are allowed if the final table has columns.
- `columnStyle(3,14,MONEY)` uses a one-based inclusive physical range and also applies to ordinary functional rows. `columnStyle(ids("start","end"), DATE)` matches exact detail field IDs. Unmatched IDs have no effect. A manual row style overrides the physical range.
- Detail body precedence runs from INI through workbook theme, sheet and block body defaults, group, physical range, field ID, individual field, band colors, row rules, individual field rules and inline cell. Headings resolve separately from default bold through sheet, block, group, field and inline settings.
- `styleWhen(predicate, a,b)` and `styleBy(record -> ...)` run in declaration order during export. A null selection keeps existing styles. Sampling never repeats a callback. Return reusable constants. For rules that recalculate after spreadsheet edits use `conditionalFormat`.
- Both Field and Style offer `date()`, `dateTime()`, `decimal(2)` and `percent(1)`. Style also offers `indent(2)`, `top()`, `verticalCenter()`, `bottom()`, `borderBottom("#17365D")` and the other three sides. Side colors override a general border color.

Generated detail headings containing line breaks now wrap by default. When Details has no explicit heading height, SheetWeave estimates a height from the font size and line count, capped at 409 pt. Use `headerStyle(style().noWrap())` to opt out.

## Themes and diagnostics

[ThemeReport](../examples/ThemeReport.java) demonstrates immutable `theme().body(...).header(...).row(...).role("amount", ...)`. The three defaults target generated data, generated headings and ordinary functional rows respectively. `workbook(...).theme(company)` installs defaults. `sheet(...).theme(local)` overlays individual properties, including existing roles. For groups, fields, blocks and cells, `role("amount")` resolves before that object's explicit style. Unknown roles fail when used. `company.style("amount")` returns a reusable immutable style.

Use `component("title", ctx -> row("Page " + ctx.page))` or `block.named("totals")`. The read-only context includes physical and logical sheet names, one-based page, path, format, theme, inherited styles and `measure`. Check `measure.fits(n)`, `firstColumn` and `availableColumns` within the current lane. `displayWidth(text)` estimates text units and `rawWidth("30mm")` converts lengths. The factory runs per occurrence when the plan opens. It should never scan the source.

`pageHeader(...)` and `pageFooter(...)` repeat ordinary rows around each worksheet body, including empty exports. They appear in the grid. Leave room for these rows and the field heading under the worksheet limit. With one title row use `freeze(0,2).filter(2)`. Inferred filters exclude both decorations. Use repeatable sources for repeated blocks.

- `debug(System.out::println)` emits resolved column positions, component bounding ranges, unmatched INI entries across the workbook and error locations where available. A matched but overridden rule counts as used. Layout and sampling failures can precede a physical row. Events omit cell values but metadata such as field IDs may be sensitive. Callbacks are synchronous. User getter exceptions propagate unchanged.
- `measure()` fills `ExportStats.phases` with cumulative `elapsedNanos`, `samples` and `sampledPeakHeapBytes`. The layout phase covers opening functional blocks and sampling. Rows includes setup and iteration. Finalizing covers closing the workbook package. Later transfer, publication and encryption work falls outside these timings. JVM heap samples at transitions, snapshots and every 1,024 rows include other jobs and can miss spikes. `styleCacheHits` and `styleCacheMisses` count prepared overlays. Measurements are disabled by default.

## XLSX review workbooks

See [OfficeReport.java](../examples/OfficeReport.java) for an executable example. Recompile downstream applications after this upgrade because the JVM return types of `dataTable`, `Details.rows` and `pagedSheet` have changed. The returned types remain assignable to RowBlock and SheetSpec.

### Row and column rules

- Apply `striped()` or `striped(odd,even)`, `rowStyleWhen(predicate, styles...)` and `rowStyleBy(item -> style)` before general block or sheet methods. Each selector runs once per record, in declaration order. Null leaves the current row unchanged. Each physical page starts on the odd band. DataTable returns a new plan. PagedSheet and Details are mutable builders. On Details use `backgrounds(odd,even)` for custom bands.
- `columns("net","tax").width(18).style(MONEY).right().end()` matches exact field IDs. `columns(3,14).format("0.00").wrap().visible()` selects an inclusive one-based physical range. Also available are `left()`, `center()`, `hidden()` and `hidden(boolean)`. Chain another selection or call `end()` to return to the sheet. ID styles target detail bodies. Physical styles include functional rows.
- For widths and visibility the physical range wins over ID, field, group and INI. The last repeated physical setting wins. A fixed range or ID suppresses that column's legacy sampling request. Specify fixed widths for consistent pages and size formatted numbers for the longest displayed value.

### Reading and navigation

- `freezeHeader()` freezes through the first generated detail heading. `freezeHeader(1)` also freezes column A. `autoFilter()` on SheetSpec applies to just that first detail table, even after dynamic title rows or inside a lane. The low-level matching method is `Sheet.filterDetails()`. A manual layout uses `freeze(columns,rows)` and `filter(headerRow)`. Smart freezing buffers the title prefix only, up to 1,048,576 XML characters or 2 MiB of binary records. For larger introductions specify the frozen row count.
- `autoHeight()` estimates the height of explicitly wrapped plain text while writing the current row. It uses fixed column widths, line breaks and font size, capped at 409 pt. Explicit heights win. Exact font metrics, rich text and vertical merges are outside the estimate. It never changes column widths.
- `zoom(90)` accepts 10 through 400 percent. `focus("B4")` selects and scrolls to a cell. `tabColor("#167C80")` colors a tab. `groupRows(4,8)` and `groupColumns(3,5,true)` use one-based physical ranges. A true third argument collapses the group. Up to seven levels are supported. A collapsed group needs a following row or column for its marker. Hidden and collapsed cells remain in the file.
- `workbook(...).contentsSheet()` appends a linked **Contents** tab once all visible pages are known. Supply a unique name with `contentsSheet("Overview")`. It opens by default unless a sheet was marked active. Each visible worksheet uses one native link. Hidden and validation helper sheets are excluded.
- **XLSB** supports row rules, column selections, automatic heading location, height estimation, zoom and contents links. Tab color, focus and outlines are XLSX-only and ignored by XLSB.

### Export cost controls

`compressionLevel(0..9)` sets the ZIP compression level, with 0 disabling compression. Omitting it keeps the JDK default. For fixed-width exports use `sampleMemoryLimitMB(0)` to reject active legacy samples. A positive setting limits estimated live sample storage across open tables in MiB. It charges row and cell overhead plus text length. JVM overhead, caller data, driver buffering, styles and destination buffers are outside this estimate. The budget is returned as each sample finishes replaying. Exceeding it aborts the export. Use staged path publication when partial output would be unacceptable.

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

Each property resolves in order, with later settings winning. Within each profile, apply [global], then the logical sheet name such as [Details], then the physical page such as [Details 2]. Later files overlay earlier files. **Migration** — paged sheets now inherit logical defaults. Set explicit page overrides where needed. Java theme, field and inline cell follow, including explicit false, General format and auto width. A Java sheet range suppresses INI width. Java ID width overrides a field width. Width affects the physical column. Body alignment, bold, wrapping and Excel formats leave headings unchanged. A display code does not parse a string into a date.

See [report.ini](../examples/report.ini). `auto` means `auto(100,8,60)` with a row count and min/max character widths. `width=auto(50,10,32)` samples each page separately. Fixed Java widths suppress INI sampling. The sample budget uses the largest effective prefix times all table columns.

`hidden`, `visible`, `hidden=true` and `visible=false` control visibility. Later scopes win in this order — INI, field group, field, `columnHidden("id",false)`, physical range such as `hideColumns(2,4)` or `columnHidden(2,4,false)`. Conflicting declarations for a shared column fail. Hidden values are still exported. Use `whenField(allowed, () -> field("Name", String::toString))` to omit a column and skip its factory.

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
