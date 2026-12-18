# SheetWeave · 织表

Java 8 Excel reports with HTML-style table templates and SCSS-style nested styles, written directly with JDK ZIP and XML APIs.

用 HTML 风格结构描述报表，用 SCSS 风格嵌套语法复用样式，用 Java 提供数据。

**Status: 0.1.0-SNAPSHOT / experimental.** This is a working foundation, not a complete browser, Sass compiler or production reporting platform. API and template grammar may change before 1.0.

## Requirements / 构建

- JDK 8 or later; Maven 3.6.3 or later.
- Zero runtime dependencies. JUnit is test-only.
- Generation only (.xlsx). No workbook reader.

```sh
mvn clean verify
mvn install
```

The GitHub Actions workflow tests Java 8, 17 and 21. Compiler release is 8, including Java API compatibility when compiling on newer JDKs. Maven coordinates below work **after local installation**; this project is not published to Maven Central.

```xml
<dependency>
    <groupId>io.github.chrislee0</groupId>
    <artifactId>sheetweave</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## Quick start / 使用示例

Put templates and styles in your application's `src/main/resources/reports/`:

### XML validation and editor completion / 模板约束与提示

Use `.sw.xml` with an XML-aware editor. Copy [sheetweave.xsd](src/main/resources/sheetweave.xsd) next to your template and add the following namespace and schema location. Paths are relative to the template. The [working sample](src/test/resources/sales.sw.xml) points to the schema in this repository.

在 IntelliJ IDEA 中按 XML 打开模板。将光标放在 `<tr ` 后或 `<tr>` 内输入 `<` 后调用代码补全，分别查看属性或子元素。若编辑器无法解析命名空间，可把 `urn:sheetweave` 映射到本地 XSD。旧文件仍可加载，使用 .html 后缀时编辑器可能按 HTML 解析。

The bundled schema runs before rendering in all modes. No external schema is fetched. To check structure without binding data, call `SheetWeave.create().templateResource("reports/sales.sw.xml").validateTemplate();`. Errors include line and column. Expressions, model properties, overlapping spans and final row counts require rendering. XSD cannot suggest Java model fields. Templates must declare the correct namespace. Unknown elements, malformed loops, invalid nesting and missing required attributes now fail even in hidden blocks.

**sales.sw.xml** — XML-well-formed HTML-style syntax (closing tags required):

```html
<sw:workbook xmlns:sw="urn:sheetweave"
             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
             xsi:schemaLocation="urn:sheetweave sheetweave.xsd">
    <sw:sheet name="销售报表" widths="24,18" class="report">
        <sw:text span="2" class="title" height="30">销售报表</sw:text>
        <sw:spacer rows="1" />
        <table>
            <thead>
                <tr><th>客户</th><th>销售额</th></tr>
            </thead>
            <tbody>
                <tr sw:each="order : orders">
                    <td sw:value="order.customer" />
                    <td sw:value="order.amount" class="money" />
                </tr>
            </tbody>
        </table>
        <sw:text sw:if="showNote">备注：<sw:out value="note" /></sw:text>
    </sw:sheet>
</sw:workbook>
```

**sales.scss**:

```scss
.report {
    font-family: "微软雅黑";
    font-size: 11pt;

    .title {
        font-size: 20pt;
        font-weight: bold;
        text-align: center;
    }

    thead {
        th {
            background-color: #305496;
            color: #ffffff;
            font-weight: bold;
        }
    }

    .money {
        text-align: right;
        -excel-number-format: "#,##0.00";
        &.negative { color: #c62828; }
    }
}
```

```java
Map<String, Object> order = new HashMap<>();
order.put("customer", "客户 A");
order.put("amount", new BigDecimal("12345.67"));

try (OutputStream output = Files.newOutputStream(Paths.get("sales.xlsx"))) {
    SheetWeave.create()
        .templateResource("reports/sales.sw.xml")
        .stylesheetResource("reports/sales.scss")
        .bind("orders", Arrays.asList(order))
        .bind("showNote", true)
        .bind("note", "已复核")
        .writeTo(output);
}
```

Import `io.github.chrislee0.sheetweave.SheetWeave`, standard `java.io`, `java.nio.file`, `java.util`, and `java.math.BigDecimal` types as needed. `.template(String)` and `.stylesheet(String)` accept text directly.

## Output modes / 输出模式

Breaking change: `build()` returns a complete XLSX as `byte[]`. Use `writeTo` for streaming.
The default MEMORY mode buffers the compressed workbook before touching your destination.
STREAMING writes each completed row forward. TEMP_FILE writes a compressed workbook to disk and copies it only after successful generation. All modes leave the destination open. The mode applies to `writeTo`. Calling `build()` always returns an in-memory byte array.

### Staged downloads / 临时文件下载

```java
SheetWeave.create().mode(SheetWeave.Mode.TEMP_FILE)
    .tempDirectory(Paths.get("/data/sheetweave/instance-1"))
    .templateResource("sales.sw.xml").stylesheetResource("sales.scss")
    .bind("orders", cursor).bind("showNote", false)
    .writeTo(output);
```

Each export creates a unique compressed file. Missing directories are created. Omitting tempDirectory uses the JVM default. Automatic cleanup runs after copying, on generation errors, on cancellation by exception and on failed transfers. A failed transfer can still leave partial bytes at the destination. Deletion failures are logged and propagated or suppressed on the original failure.

For database exports, call `report.stage()` while the cursor is open and return the TempWorkbook from the transactional service. The controller owns the result and should close it even if the client disconnects.

```java
try (TempWorkbook file = service.generateReport()) {
    response.setContentLengthLong(file.size());
    file.writeTo(response.getOutputStream());
}
```

For direct row APIs, generate and close the writer inside the callback.

```java
try (TempWorkbook file = TempWorkbook.generate(dir, stream -> {
    try (XlsxWriter book = new XlsxWriter(stream)) {
        book.sheet("Orders").row("ID", "Status").row("001", "Open");
    }
})) {
    file.writeTo(output);
}
```

Recovery after a process crash is explicit. Only at startup, before any work, in a private existing directory that no other process uses, call `TempWorkbook.cleanupBefore(dir, Instant.now().minus(Duration.ofDays(1)))`. This removes older regular files matching `sheetweave-*.xlsx.part`. It cannot detect live exports. Use separate directories per instance. Avoid sweeping the shared system temp directory.

```java
SheetWeave.create().mode(SheetWeave.Mode.STREAMING)
    .templateResource("sales.sw.xml").stylesheetResource("sales.scss")
    .bind("orders", cursor).bind("showNote", true).bind("note", "已复核")
    .writeTo(output);
```

固定布局用模板。表头和表尾写在循环外，明细使用 `sw:each`。数据源可以是只遍历一次的 Iterable，例如 MyBatis Cursor。请在事务内完成输出并关闭游标。同一个游标只绑定到一个循环。不要在遍历期间用同一连接执行其他查询。

For Java-controlled layout, use the forward-only writer. For an in-memory result, pass a ByteArrayOutputStream and read it after closing the writer.

```java
try (XlsxWriter book = new XlsxWriter(output)) {
    XlsxWriter.Sheet sheet = book.sheet("Orders").width(24, 16).freeze(1, 2)
        .title("Orders", 2).row("Customer", "Amount");
    long count = 0;
    for (Order order : cursor) {
        sheet.row(order.getCustomer(), order.getAmount());
        count++;
    }
    sheet.row("Rows", count);
}
```

Set widths and freeze panes before writing. A new sheet finalizes the previous one. Use `styledRow(Collections.singletonMap("font-weight","bold"), "Name", "Value")` for a row style.
See [StreamingReport.java](examples/StreamingReport.java) for explicit rotation every million details. Templates reject overflow. Reserve space for headers and footers within 1,048,576 rows and 16,384 columns.
On failure discard the destination. For atomic publication write to a temporary file and move it after success.

A complete runnable example is in [`examples/SalesReport.java`](examples/SalesReport.java). The round-trip test and resources demonstrate multi-row headers, conditional rows and branching.

## Implemented template grammar

| Construct | Behavior |
|---|---|
| `sw:workbook` / `sw:sheet` | Multiple named sheets |
| `sw:sheet widths="24,18"` | Sheet-wide widths in approximate Excel character units |
| `sw:sheet freeze-rows="4"` | Freeze top four physical rows |
| `sw:sheet freeze-cols="1"` | Freeze the first column, optionally together with rows |
| `sw:text span="2" height="30"` | Text/bound value, optional horizontal merge and point height |
| `sw:spacer rows="1"` | Vertical blank rows |
| `table`, `thead`, `tbody`, `tfoot`, `tr`, `td`, `th` | Tables render top to bottom in source order |
| `rowspan` / `colspan` | Merged cells; overlapping spans and Excel bounds are rejected |
| `sw:value="order.amount"` | Preserve bound scalar type |
| `sw:each="order : orders"` on `tr` | Iterate an `Iterable` or array |
| `sw:index="loop"` | `loop.index`, `number`, `first`, `even`; index is before filtering |
| `sw:if="condition"` | On blocks, sections or rows; omitted content takes no space |
| `sw:choose`, `sw:when test="..."`, `sw:otherwise` | First matching textual branch inside a cell/text block |
| `sw:out value="note"` | Convert a scalar to inline text |

Conditions on individual cells are rejected to avoid column shifts. Nesting tables inside cells is not supported. Sections render in source order, including `tfoot`. Cell content supports literal text, nested `span`, `sw:out` and `sw:choose`; arbitrary inline HTML is not supported. A `sw:value` cell must otherwise be empty. Text content is trimmed at its outer edges.

## Expressions and data types

- Property paths through Maps or public JavaBean getters: `order.customer.name`.
- Literals: `null`, `true`, `false`, decimal numbers, quoted strings.
- Conditions: boolean property, `!boolean`, or **one comparison**: `order.amount >= 10000`, `order.status == 'PAID'`, `note != null`.
- Ordered comparisons require numbers. Decimal comparisons use `BigDecimal`.
- In XML attributes, escape `<` as `&lt;` and `&` as `&amp;`.
- Unknown fields and null intermediate paths raise errors. A known property with a null value produces a blank cell.
- No method-call syntax, arbitrary class access, constructors, script execution, arithmetic, `&&`, `||` or ternaries in this version.
- JavaBean getters still execute application code: bind trusted DTOs, not arbitrary executable objects.
- Numeric values remain numbers, booleans remain booleans; `LocalDate`, `LocalDateTime` and `java.util.Date` are supported. Default formats are `yyyy-mm-dd` for LocalDate, `hh:mm:ss` for LocalTime and `yyyy-mm-dd hh:mm:ss` for date-times. `java.util.Date` conversion follows the JVM default timezone; prefer `LocalDate`/`LocalDateTime` for predictable local report values.
- Numeric inputs exceeding 15 significant digits or double range are rejected. Bind identifiers/high-precision decimals as **String** when exact text preservation is required. Excel's underlying numeric representation is floating point.
- Strings beginning with `=` remain strings, never implicit formulas.

## SCSS-style subset

Supported:

- Nested rules: `.report { .money { ... } }`.
- A single leading parent reference: `&.negative`, `& .child`.
- Comma-separated selector lists, including nested combinations.
- Type selectors (`sheet`, `text`, `table`, `thead`, `tr`, `td`, `th`), `.class`, `#id`, `*`, compound selectors and descendant selectors.
- `/* comments */`, quoted values including semicolons in Excel number formats.
- Specificity: ID count, then class count, then type count; later declarations win ties.
- Inheritance: font family/size/weight/style, text color and horizontal alignment. Backgrounds and number formats do not inherit. Apply number formats to the actual cell class.
- `sw:` is stripped for type matching: `sw:sheet` matches `sheet`.

Supported properties:

| Property | Values |
|---|---|
| `font-family` | Font name; quotes optional |
| `font-size` | Integer `pt`, 1–409 |
| `font-weight` | `normal`, `bold` |
| `font-style` | `normal`, `italic` |
| `color`, `background-color` | `#RRGGBB` |
| `text-align` | `left`, `center`, `right` |
| `vertical-align` | `top`, `middle`, `bottom` |
| `-excel-number-format` | Excel display code for numbers, dates and times |
| `-excel-date-format` | Alias for the same Excel display code |
| `-excel-wrap-text` | `true`, `false` |

Unknown properties fail during parsing; invalid property values fail when the rule is applied. No Sass variables, mixins, imports, interpolation, functions, pseudo-classes, child/sibling combinators, inline `style`, `!important`, borders, flexbox or CSS grid yet. `.negative` is a class you explicitly attach; automatic conditional class binding is planned. This is **not full Sass/SCSS compatibility**.

## Design and limits

See [`docs/architecture.md`](docs/architecture.md) for the design and staged roadmap.

- XML parser rejects DOCTYPE, external entities and external schema access.
- Stylesheets and templates are application-owned configuration, not an untrusted public upload service. This is not a resource-exhaustion sandbox.
- Streaming retains the template DOM, bound model, current row, sheet names, style cache, ignored error ranges, custom properties and merge references (100,000 per sheet). Avoid per-row merges and preloading data. Text uses inline strings. Merged values and styles are written at the top left.
- A merged area is limited to 1,000,000 physical cells; distinct styles to 10,000 per workbook.
- No automatic width/height measurement. Fonts and wrapping depend on the spreadsheet viewer.
- The sheet has one shared column grid. Independent nested/side-by-side table grids are not implemented.
- No formula evaluation, images, charts, template workbook import, automatic subtotals or dynamic whole-column removal yet.
- Error messages identify expressions/elements; SCSS parser errors include line numbers. Exact template source-position diagnostics are planned.

## Contributing

Run `mvn clean verify` before submitting a pull request. Add ZIP and XML assertions for observable workbook behavior. Keep Java 8 compatibility, fail clearly on unsupported grammar, and document any syntax change. See [`CONTRIBUTING.md`](CONTRIBUTING.md).

## License

MIT.

## Rich text, gridlines and error checks / 富文本与工作表设置

```xml
<sw:workbook xmlns:sw="urn:sheetweave">
  <sw:property name="Source" value="Orders"/>
  <sw:sheet name="Report" show-grid-lines="false" freeze-rows="1">
    <sw:ignore-error range="A2:A1048576" type="numberStoredAsText"/>
    <table>
      <tr><th>ID</th><th>Status</th></tr>
      <tr sw:each="order : orders">
        <td sw:value="order.id"/>
        <td>Status: <span class="alert"><sw:out value="order.status"/></span></td>
      </tr>
    </table>
  </sw:sheet>
</sw:workbook>
```

```scss
.alert { color: #CC0000; font-weight: bold; font-size: 14pt; }
```

See [RichReport.java](examples/RichReport.java) for the equivalent Java APIs.
All output modes use inline runs. Font family, size, color, bold and italic can vary within a cell. Background, alignment and number format apply to the entire cell.
Use `Cell.of(value).attribute("background-color","#FFEEDD")` to override supported style keys.
Use `sw:value` to bind a RichText object directly. The combined text limit is 32,767 UTF-16 units.
Workbook properties are strings. A template property supersedes a same-name builder property.
Use `hideGridLines()` before the first row. This changes the worksheet view only.
Use `ignoreErrors("A2:A100", IgnoredError.NUMBER_STORED_AS_TEXT)` before switching sheets.
Checks affect Excel indicators only. Keep identifiers as strings to preserve leading zeros.
Prefer a single rectangle over thousands of individual references. Repeated declarations for the same range combine checks.

## Custom formats / 自定义数字与日期格式

Use Excel display codes. The cell keeps its numeric value, including decimal places hidden by formatting. Dates and times use Excel serial numbers. Text such as "2026-12-18" stays text. Bind a LocalDate to use date formatting.

```xml
<tr>
  <td sw:value="item.amount" class="amount"/>
  <td sw:value="item.rate" format="0.00%"/>
  <td sw:value="item.created" class="timestamp"/>
</tr>
```

```scss
.amount { -excel-number-format: '#,##0.00;[Red](#,##0.00);"-"'; }
.timestamp { -excel-date-format: 'yyyy-mm-dd hh:mm:ss.000'; }
```

The XML `format` attribute on `td`, `th` and `sw:text` overrides stylesheets and type defaults. In Java, use `Cell.of(amount).numberFormat("#,##0.00")` or `Cell.of(day).dateFormat("dd/mm/yyyy")`. Both methods set the same property, so the last call wins. See [FormatReport.java](examples/FormatReport.java).

Use Excel codes in all modes. Excel interprets `mm` as minutes after hours or before seconds and as months in dates. A rate of 0.125 displays as 12.50% with `0.00%`. Quote SCSS codes containing semicolons. The writer passes nonblank codes to Excel without checking the full format grammar. The workbook supports up to 200 distinct custom codes. Reuse codes across rows.
