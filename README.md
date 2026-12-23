# SheetWeave

**English** · [简体中文](README.zh-CN.md)

Generate Excel `.xlsx` and `.xlsb` reports in Java 8 with no runtime dependencies beyond the JDK. Write rows directly when you control the data loop, or describe a report in XML and style it with nested SCSS-like rules. Both APIs support both file formats.

**0.1.0-SNAPSHOT · Experimental.** Creates new workbooks only. [Examples](examples/README.md) · [AI guide in Chinese](docs/SheetWeave-AI-Guide.md) · [Architecture](docs/architecture.md) · [Benchmarks](benchmarks/README.md)

[XML and SCSS reference · tags, attributes and selectors](docs/Template-Reference.md)

## Export a list or cursor

Define columns once. Pass a list or a single-use `Iterable<Order>` as `orders`. See [QuickStart.java](examples/QuickStart.java) for the complete Java 8 program.

```java
Details.<Order>create()
    .column("Order", 16, o -> o.id)
    .column("Date", 14, o -> o.day).date().center()
    .column("Amount", 16, o -> o.amount).decimal().right()
    .column("Tracking", 16, o -> Cell.link("https://example.org/track/" + o.id, "Track"))
    .headerColors("#40454C", "white").striped().borders("#94A8BC")
    .export("Orders", orders)
    .writeTo(Paths.get("target/orders.xlsx"));
```

The path selects XLSX or XLSB. Each page has a frozen, filterable header and up to 1,000,000 data rows by default. To stream an HTTP response, replace the last line with `.format(ExcelFormat.XLSX).writeTo(response.getOutputStream());`. Set the download headers before writing.

**Upgrading a pre-release build** · Import the top-level `io.github.chrislee0.sheetweave.Sheet` and recompile. The callback type is `WorkbookExport.Report`. `writeTo(OutputStream)` now streams by default, including XML reports. Use `.mode(SheetWeave.Mode.MEMORY)` to buffer before sending or `.stage()` to finish on disk first. See [output modes](#output) for large XLSB files.

## Find an API

| Task | Guide |
|---|---|
| Write formulas, native and formula hyperlinks | [Formulas and links](#links) |
| Reuse dropdowns and reject invalid input | [Dropdowns](#dropdowns) |
| Gray out cells and restrict input by row | [Linked fields](#rules) |
| Encrypt files, protect sheets and filter rows | [Protection](#protection) |
| Define headers and fields together, alternate row colors | [Details](#details) |
| Compose reports and stream side by side | [Components](#components) |
| Write binary Excel files or stream to HTTP | [XLSB](#xlsb) |
| Export rows or create multiple sheets | [Java quick start](#java-start) |
| Combine fixed headers, variable-length details and footers | [Complete template](#template) |
| Look up tags, bindings and conditions | [Template reference](#grammar) |
| Format cells, merged borders and text runs | [Styles](#styles) · [Rich text](#rich) · [Numbers and dates](#format) |
| Set widths, freeze panes or suppress Excel warnings | [Sheet settings](#sheet) |
| Choose memory, direct streaming or disk staging | [Output modes](#output) |
| Export from MyBatis, manage transactions and rotate sheets | [Large exports](#large) |
| Diagnose errors and check workbook limits | [Troubleshooting](#limits) |

## Installation

Use JDK 8 or later and Maven 3.6.3+. Run these commands at the repository root. JUnit is used only by tests.

```bash
mvn clean verify
mvn install
```

After installing locally, add this dependency to your application's `pom.xml`. Other build machines need the same artifact installed locally or published to your team's Maven repository.

```xml
<dependency>
    <groupId>io.github.doc-weave-kit</groupId>
    <artifactId>sheetweave</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

Run these [examples](examples/README.md) from the repository root. On Windows, use `;` instead of `:` between Java classpath entries.

```bash
mkdir -p target/examples
javac -encoding UTF-8 -cp target/classes -d target/examples examples/*.java
java -cp target/examples:target/classes QuickStart
java -cp target/examples:target/classes:examples HybridReport
java -cp target/examples:target/classes SalesReport
java -cp target/examples:target/classes CellReport
java -Xmx32m -cp target/examples:target/classes StreamingReport
java -Xmx32m -cp target/examples:target/classes StreamingReport XLSB
java -Xmx32m -cp target/examples:target/classes:examples ComponentReport 1000000
java -cp target/examples:target/classes:examples DeliveryReport XLSX
```

| Program | Output | Features |
|---|---|---|
| [QuickStart.java](examples/QuickStart.java) | `target/orders.xlsx` | Typed columns, dates, money and tracking links |
| [HybridReport.java](examples/HybridReport.java) | `target/hybrid.xlsx` | XML cover and three automatically paged Java detail sheets |
| [SalesReport.java](examples/SalesReport.java) | `target/sales.xlsx` | [Template](examples/sales/sales.sw.xml), [stylesheet](examples/sales/sales.scss), merged headers |
| [CellReport.java](examples/CellReport.java) | `target/cells.xlsx` | Number formats, a formula and rich text |
| [StreamingReport.java](examples/StreamingReport.java) | `target/large.xlsx` or `target/large.xlsb` | 1,000,001 records across two detail sheets, followed by a summary |
| [ComponentReport.java](examples/ComponentReport.java) | `comparison.xlsx` and `comparison.xlsb` | [Parallel tables](examples/components/Report.sw.xml), component schema and unequal inputs |
| [DeliveryReport.java](examples/DeliveryReport.java) | `Delivery-Report.xlsx` / `Delivery-Report.xlsb` | [Two sheets](examples/delivery/Report.sw.xml), merged title, warehouse totals and 18 striped detail columns |

<a id="details"></a>

## Detail tables and alternating colors

Place `sw:details` inside a sheet, component or lane. Move a single `sw:column` to reorder the header, field, width and format together. See the [18-column layout](examples/delivery/Details.sw.xml) and [Java source](examples/DeliveryReport.java).

```xml
<sw:details data="records" header-height="28" row-height="22"
            odd-background="#E6F3FF" even-background="white"
            odd-color="navy" even-color="black">
  <sw:column header="ID" field="id" width="12" align="center"/>
  <sw:column header="Owner" field="owner.name" width="24"/>
  <sw:column header="Due Date" field="due" width="16" align="center" format="yyyy-mm-dd"/>
  <sw:column header="Amount" field="amount" width="18" align="right" format="#,##0.00"/>
</sw:details>
```

- `data` resolves to an array or `Iterable`. Fields are relative to each Map or JavaBean and support nested paths. An empty source still produces a header. Supply typed dates and numbers. Formats affect display only.
- Choose one of `width`, `width-pixels` or `width-raw` per column. Styles use the existing `table thead tr th` and `table tbody tr td` selectors. Set `header-class` for the header and `class` for the body. Explicit `align` and `format` override body styles.
- All four color attributes are optional. Set only `odd-background` to keep the other colors from the stylesheet. Band colors override base colors and explicit `Cell` attributes win. Each table starts with an odd body row.
- Regular `<table>` accepts the same color attributes. Only emitted body rows with a `td` advance the counter. Filters, headers and footers do not affect parity. Use regular tables for complex headers, merges or filtering.
- Java callers can use method references. `center()`, `align(...)` and `format(...)` configure the last declared column. `rows(...)` snapshots the layout and opens the iterator lazily.

```java
Details<Order> layout = Details.<Order>create()
    .column("ID", 12, Order::getId).center()
    .column("Owner", 24, o -> o.getOwner().getName())
    .column("Due Date", 16, Order::getDue).center().format("yyyy-mm-dd")
    .column("Amount", 18, Order::getAmount).align("right").format("#,##0.00")
    .borders("#94A8BC")
    .backgrounds("#E6F3FF", "white")
    .foregrounds("navy", "black");

sheet.freezeTopRow().details(layout, orders);
```

### Which detail method should I use?

| Call | Behavior |
|---|---|
| `layout.export("Orders", rows)` | Lazy report for one dataset. Call `writeTo`, `build` or `stage` to consume it. An optional third argument sets the page size. |
| `book.details("Orders", layout, rows)` | Append paged sheets to an open workbook. Returns a `long` count. Pass a page size and optionally a setup callback for each sheet. |
| `sheet.details(layout, rows)` | Append one block to the current sheet. You control views, titles and available rows. |
| `layout.rows(rows)` | Snapshot a `RowBlock` for composition, including horizontal lanes. |
| `sheet.header("ID", "Name").rows(data)` | Write an `Iterable<Object[]>` directly. Use `Header.of(label, width)` when widths matter. |

Omit the width with `column(label, getter)`. Use `center()`, `right()`, `date()`, `dateTime()`, `decimal()` (`#,##0.00`) and `percent()` (`0.00%`) for the last column. `align(...)` and `format(...)` accept explicit values. `heights(28, 20)` sets header and body heights in points. `borders("#94A8BC")` draws thin borders around every header and data cell. Omit it to keep the default borderless layout. `striped()` chooses light blue and white. Set `backgrounds(odd, even)` and `foregrounds(odd, even)` for custom bands.

For fixed covers plus paged data, call `cover.appendTo(book, bindings)` before `book.details(...)`. See [HybridReport.java](examples/HybridReport.java).

<a id="components"></a>

## Components and horizontal layout

Blocks stack vertically by default. Group them in `sw:horizontal` to align them at the top and reserve columns with `sw:lane`. Here the left side uses A and B, C stays empty and the right side uses D and E. The footer follows the taller side.

```xml
<sw:workbook xmlns:sw="urn:sheetweave" xmlns:ui="urn:components">
  <sw:sheet name="Compare">
    <sw:text span="5">Comparison</sw:text>
    <sw:horizontal gap="1">
      <sw:lane columns="2"><ui:List label="Current" data="{left}"/></sw:lane>
      <sw:lane columns="2"><ui:List label="Previous" data="{right}"/></sw:lane>
    </sw:horizontal>
    <sw:text>End</sw:text>
  </sw:sheet>
</sw:workbook>
```

Save the template as `compare.sw.xml` on the classpath. Include [List.sw.xml](examples/components/List.sw.xml) and [List.scss](examples/components/List.scss) under `components/` on that classpath. Each source may be an array or an `Iterable`.

```java
SheetWeave builder = SheetWeave.create()
    .componentResource("List", "components/List.sw.xml", "components/List.scss")
    .templateResource("compare.sw.xml");
CompiledTemplate report = builder.compile();

report.render().mode(SheetWeave.Mode.STREAMING).format(ExcelFormat.XLSB)
    .bind("left", leftCursor).bind("right", rightCursor).writeTo(output);
```

- **Reuse.** `compile()` validates XML and compiles dependencies, expressions and styles without opening cursors. Share the plan across threads and use a fresh `render()` for each export. Set bindings, document properties, format and mode on that new builder. Shared callbacks must be thread safe. For standalone templates use `SheetWeave.compile("report.sw.xml")`.
- **Props.** Register strings with `.component("List", xml, scss)`. Inside `sw:component`, declare `<sw:prop name="label" type="String" required="true"/>` under `sw:props`. Types include String, Integer, Boolean, LocalDate, Iterable and Object. Optional props accept a literal `default`. Use plain attribute values for literals and `{path}` for dynamic bindings checked during rendering. A title can use `sw:span="columns"` for dynamic width.
- **Scope.** Components see props and root bindings via `context.name`. Styles are local. See [Section.sw.xml](examples/components/Section.sw.xml) and [Report.sw.xml](examples/components/Report.sw.xml). Direct child blocks fill `<sw:slot/>`. A `<sw:fill name="footer">` supplies a named slot. Slot contents retain the caller’s variables and styles. Nested calls are supported. Duplicate slots, unknown props and dependency cycles fail compilation.
- **Layout.** `columns` reserves physical columns. `gap` counts blank columns and defaults to zero. Lanes can contain nested layouts. The tallest requested row height wins. Rowspans count toward lane height. Overflow fails and column widths remain sheet-wide. Each active lane contributes at most one visible row per round. Filters may consume multiple source records. Short lanes leave blank space. Use distinct one-shot inputs and close cursors yourself. Ensure your JDBC driver supports simultaneous results or use separate connections.
- **Editor support.** The example writes `builder.componentSchema()` and the core XSD to `target/schema/`. Reference both in `xsi:schemaLocation` and regenerate after changing registrations. Runtime validation works offline from the registry.
- **Java components.** Register `.component("Footer", (data, context) -> Collections.singletonList(new Object[]{"Source", data}).iterator())` and call `<ui:Footer data="{source}"/>`. Supply a fresh lazy iterator per call. Cells accept `Cell`, `RichText` or ordinary values.

### Composition in Java

Append blocks to a `Sheet` with `Iterable<Object[]>` inputs.

```java
sheet.blocks(
    RowBlock.row("Comparison"),
    RowBlock.horizontal(1,
        RowBlock.lane(2, RowBlock.rows(leftRows)),
        RowBlock.lane(2, RowBlock.rows(rightRows))),
    RowBlock.row("End")
);
```

<a id="xlsb"></a>

## Writing XLSB

Streams and buffers default to XLSX. Select `.format(ExcelFormat.XLSB)` with the same XML template, styles and bindings. Set the filename and response type to match. The `orders` argument can be a one-pass database cursor.

```java
ExcelFormat format = ExcelFormat.XLSB;
response.setContentType(format.contentType());
response.setHeader("Content-Disposition", "attachment; filename=orders." + format.extension());
SheetWeave.create()
    .format(format)
    .mode(SheetWeave.Mode.STREAMING)
    .templateResource("sales.sw.xml")
    .stylesheetResource("sales.scss")
    .bind("orders", orders)
    .bind("showNote", false)
    .writeTo(response.getOutputStream());
```

For direct Java output, supply an `Iterable<String> ids` and an `OutputStream output`. The loop can start without a row count.

```java
try (XlsbWriter book = new XlsbWriter(output)) {
    Sheet sheet = book.sheet("Orders").freezeTopRow()
        .header(Header.of("ID", 16), Header.of("Status", 20));
    for (String id : ids) sheet.row(id, "Open");
    sheet.ignoreErrors("A2:A1048576", IgnoredError.NUMBER_STORED_AS_TEXT);
}
```

To select a format at runtime, use `try (WorkbookWriter book = format.writer(output))`. Both writers support multiple sheets, merged borders, RGB and CSS colors, rich text, panes, widths, gridlines, ignored errors, document properties and number and date formats. Both return the same top-level `Sheet` type.

**Choosing a delivery mode**

- `STREAMING` and `new XlsbWriter(output)` consume the source once and send compressed chunks without temporary files when unencrypted. The ZIP is complete when the writer closes. File sizes depend on the data.
- Some readers, including Calamine, require worksheet dimensions up front. Large direct streams omit the optional `BrtWsDim` when the bounds are unknown. If known, call `sheet.usedRange("A1:B1001")` before any rows or use `<sw:sheet name="Orders" used-range="A1:B1001">`. Include headers, merged spans and footers. A mismatch fails at sheet completion.
- For unknown bounds and readers requiring dimensions, use `TEMP_FILE`, `stage()`, or for small reports, `MEMORY` or `build()`. The writer buffers compressed rows to determine exact bounds in one pass over the input. Large staged sheets can use one additional compressed row file in the same directory. Cleanup runs on success and failure.
- Ordinary strings are inline. XLSB keeps distinct rich text and font combinations in a shared string table. For millions of unique rich strings, prefer XLSX or use cell styles for uniform text. XLSB font names and format codes are limited to 31 and 255 UTF-16 units respectively. Raw column widths round up to the nearest 1/256.

<a id="java-start"></a>

## 1. Java quick start

Save this program as `Orders.java`. Configure widths and panes before writing rows. Opening another sheet finalizes the previous one.

```java
import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

public class Orders {
    public static void main(String[] args) throws IOException {
        Map<String,String> header = new HashMap<>();
        header.put("font-weight", "bold");
        header.put("background-color", "#184A70");
        header.put("color", "#FFFFFF");

        try (OutputStream out = Files.newOutputStream(Paths.get("orders.xlsx"));
             XlsxWriter book = new XlsxWriter(out)) {
            book.property("Source", "Order service");
            Sheet sheet = book.sheet("Orders")
                .width(16, 20, 18).freeze(1, 2).hideGridLines()
                .title("Order details", 3)
                .styledRow(header, "ID", "Date", "Amount");

            sheet.row("000123",
                Cell.of(LocalDate.of(2026, 12, 18)).dateFormat("yyyy-mm-dd"),
                Cell.of(new BigDecimal("1234.50")).numberFormat("#,##0.00"));
            sheet.row("000124", null,
                Cell.of(-20).numberFormat("#,##0.00;[Red](#,##0.00)")
                    .attribute("font-weight", "bold"));
            sheet.ignoreErrors("A3:A4", IgnoredError.NUMBER_STORED_AS_TEXT);

            book.sheet("Summary").width(20, 12).row("Orders", 2);
        }
    }
}
```

```bash
javac -encoding UTF-8 -cp target/classes Orders.java
java -cp .:target/classes Orders
```

- `title(text, span)` writes a bold heading starting in column A. Pass a styled `Cell` to customize the heading. Use XML for vertical merges.
- `row(a, b, c)` appends a row. Use `row()` for an empty row or `row((Object) null)` for one blank cell to avoid Java varargs ambiguity.
- `styledRow(map, ...)` applies a base style to each cell. `Cell.of(value).attribute(key, value)` overrides individual properties.
- Create at least one sheet. Closing `XlsxWriter` completes the last row, workbook relationships and ZIP directory. The caller owns the destination stream.
- To keep the result in memory, pass a `ByteArrayOutputStream` and call `toByteArray()` after closing the writer.

<a id="template"></a>

## 2. Complete template example

Place the following two resources in `src/main/resources/reports/`. Copy [sheetweave.xsd](src/main/resources/sheetweave.xsd) alongside them for editor completion. The example writes a title, two header rows, two orders and a footer. You can replace the list with a one-pass `Iterable` without specifying a row count.

### 2.1 Layout · `orders.sw.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<sw:workbook xmlns:sw="urn:sheetweave"
             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
             xsi:schemaLocation="urn:sheetweave sheetweave.xsd">
  <sw:property name="ReportType" value="Orders"/>
  <sw:sheet name="Orders" widths="10,16,18,18,22" freeze-rows="3"
            freeze-cols="2" show-grid-lines="false" class="report">
    <sw:ignore-error range="B4:B1048576" type="numberStoredAsText"/>
    <sw:text id="title" span="5" height="28">Order details</sw:text>
    <table>
      <thead>
        <tr>
          <th rowspan="2">No.</th>
          <th rowspan="2">ID</th>
          <th colspan="3">Transaction</th>
        </tr>
        <tr><th>Date</th><th>Amount</th><th>Status</th></tr>
      </thead>
      <tbody>
        <tr sw:each="order : orders" sw:index="loop" sw:if="order.visible">
          <td sw:value="loop.number"/>
          <td sw:value="order.id"/>
          <td sw:value="order.date" format="yyyy-mm-dd"/>
          <td sw:value="order.amount" class="money"/>
          <td><sw:choose><sw:when test="order.amount &lt; 0"><span class="warn">Refund</span></sw:when><sw:otherwise>Paid</sw:otherwise></sw:choose></td>
        </tr>
      </tbody>
      <tfoot sw:if="showNote">
        <tr><td colspan="5">Note: <sw:out value="note"/></td></tr>
      </tfoot>
    </table>
  </sw:sheet>
</sw:workbook>
```

### 2.2 Styles · `orders.scss`

```scss
.report {
    font-family: "Microsoft YaHei";
    font-size: 11pt;
    text, th, td { border-color: #94A8BC; }
    #title { font-size: 16pt; font-weight: bold; text-align: center; }
    thead th {
        background-color: #184A70;
        color: #FFFFFF;
        text-align: center;
        vertical-align: middle;
    }
    .money { -excel-number-format: '#,##0.00;[Red](#,##0.00);"-"'; }
    .warn { color: #CC0000; font-weight: bold; }
    tfoot td { font-style: italic; -excel-wrap-text: true; }
}
```

### 2.3 Bind data and export · `TemplateOrders.java`

```java
import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

public class TemplateOrders {
    static Map<String,Object> order(String id, String amount) {
        Map<String,Object> row = new HashMap<>();
        row.put("id", id);
        row.put("date", LocalDate.of(2026, 12, 18));
        row.put("amount", new BigDecimal(amount));
        row.put("visible", true);
        return row;
    }

    public static void main(String[] args) throws IOException {
        SheetWeave report = SheetWeave.create()
            .templateResource("reports/orders.sw.xml")
            .stylesheetResource("reports/orders.scss")
            .property("Source", "Order service")
            .bind("orders", Arrays.asList(order("000123", "1234.50"), order("000124", "-20")))
            .bind("showNote", true)
            .bind("note", "Reviewed")
            .mode(SheetWeave.Mode.STREAMING);

        try (OutputStream out = Files.newOutputStream(Paths.get("template-orders.xlsx"))) {
            report.writeTo(out);
        }
    }
}
```

To run directly from the repository root, put the resources in `reports/`. The current directory on the classpath makes them visible to the example.

```bash
javac -encoding UTF-8 -cp target/classes TemplateOrders.java
java -cp .:target/classes TemplateOrders
```

Check `template-orders.xlsx`. The header merges cover `A2:A3`, `B2:B3` and `C2:E2`. Cell `B4` preserves the leading zeros, `D5` contains the number `-20`, `E5` shows **Refund** in red and `A6` reads “Note: Reviewed”.

### 2.4 Load strings or files and validate before export

`templateResource` and `stylesheetResource` load UTF-8 classpath resources. Use `template` and `stylesheet` for strings from disk, a database or a configuration service. The shorter examples below assume the imports above and an enclosing method that handles `IOException`.

```java
String xml = new String(Files.readAllBytes(Paths.get("reports/orders.sw.xml")),
                        java.nio.charset.StandardCharsets.UTF_8);
String css = ".money { -excel-number-format: '#,##0.00'; }";
Stylesheet.parse(css);  // Check stylesheet syntax only
SheetWeave report = SheetWeave.create().template(xml).stylesheet(css);
report.validateTemplate();  // No model access or output
```

Open `.sw.xml` as XML in IntelliJ IDEA. Request completion after `<tr ` for attributes or type `<` inside a row for child elements. The schema path is relative to the template. Runtime validation uses the bundled XSD offline. If compiling manually, add `src/main/resources` to the classpath.

Generation always checks the XML structure. `validateTemplate()` lets you run this check before opening a cursor. Model properties, overlapping merges and final row counts require rendering. Stylesheet parsing checks syntax. Property values are checked as styles are applied.

### 2.5 Cache and reload a template

An unchanged builder reuses its compiled plan. A new builder or a call to static `SheetWeave.compile(name)` compiles again. Keep one `TemplateCache` field per report. It loads on first use and creates fresh bindings and a workbook for each export.

```java
private static final TemplateCache ORDERS = TemplateCache.files(
    Paths.get("reports/orders.sw.xml"), Paths.get("reports/orders.scss"));

public void export(Iterable<?> orders, Path destination) throws IOException {
    ORDERS.render().bind("orders", orders).writeTo(destination);
}
```

- Call `ORDERS.get()` to warm up. Concurrent callers share one successful load. A failed load can be retried.
- `ORDERS.clear()` releases the cached reference. Active exports retain their plans.
- With `ORDERS.debug(true)`, every new `get()` or `render()` reads both files again. Switch back with `debug(false)` to cache the next load. Existing plans and builders keep their original layout.
- Use `TemplateCache.resources("orders.sw.xml", "orders.scss")` for classpath resources. Use `files` for live edits since changing source files cannot update a packaged JAR. For components see [DeliveryReport](examples/DeliveryReport.java). Capture only layout configuration in the loader.

<a id="grammar"></a>

## 3. Template reference

Declare `xmlns:sw="urn:sheetweave"` on the workbook. Table elements and `span` use no namespace. Close all XML elements. Blocks render from top to bottom in source order. Each table starts at column A.

| Element | Parent | Attributes and behavior |
|---|---|---|
| `sw:workbook` | Document | At least one sheet |
| `sw:property` | Workbook, before sheets | Required `name` and `value` for a string document property |
| `sw:sheet` | Workbook | Required `name`, optional `widths`, `widths-pixels` or `widths-raw`, `freeze-cols`, `freeze-rows`, `used-range`, `show-grid-lines`, `visibility` and `active` |
| `sw:ignore-error` | Sheet | Required `range` and `type`. Consumes no row |
| `sw:text` | Sheet | One row with optional `span`, `height`, `sw:if`, `sw:value` and `format` |
| `sw:spacer` | Sheet | `rows` defaults to 1. Supports `sw:if` |
| `table` | Sheet | Supports `sw:if` and direct `tr` children |
| `thead`, `tbody`, `tfoot` | Table | Conditional sections containing rows, in source order |
| `tr` | Table or section | `height`, `sw:each`, `sw:index` and `sw:if` |
| `td`, `th` | Row | `rowspan`, `colspan`, `sw:value` and `format`. Style headers explicitly |
| `span` | Inline content | Nestable text run styled by class or ID |
| `sw:out` | Inline content | Required `value`. Inserts text, omitting null values |
| `sw:choose` | Inline content | One or more `sw:when` branches and an optional final `sw:otherwise` |
| `sw:when` | Choice | Required `test`. First matching branch wins |
| `sw:otherwise` | End of choice | Fallback content |

Use `id` and space-separated `class` names on layout elements. Heights are integer points from 1 to 409. Spans default to 1. Each row skips columns reserved by earlier row spans. The next block starts below the last merged row.

```xml
<sw:text span="3" height="24" sw:value="reportTitle"/>
<sw:spacer rows="2"/>
<table sw:if="showSummary">
  <tr><th colspan="2">Total</th><td sw:value="total" format="#,##0.00"/></tr>
</table>
```

### Loops, conditions and expressions

```xml
<tr sw:each="item : items" sw:index="pos" sw:if="!item.hidden">
  <td sw:value="pos.number"/>
  <td sw:value="item.customer.name"/>
  <td><sw:choose>
    <sw:when test="item.amount >= 10000">Large</sw:when>
    <sw:when test="item.amount > 0">Regular</sw:when>
    <sw:otherwise>Other</sw:otherwise>
  </sw:choose></td>
</tr>
```

- Bind an `Iterable` or array with `bind("items", items)`. Object and primitive arrays are traversed directly without copying the full array. Prefer lazy iterables for large datasets. An empty collection writes no detail rows. A null loop source is invalid.
- `pos.index` starts at zero, `pos.number` starts at one, `pos.first` identifies the first item and `pos.even` uses the one-based number. Filtering happens after numbering. Filter upstream for consecutive visible numbers.
- A false `sw:if` consumes no row. Conditional cells would shift columns, so use `sw:choose` inside a fixed cell instead.
- `sw:value` preserves the data type and requires an empty element. `sw:out` interpolates text, as in `<td>Customer: <sw:out value="item.name"/></td>`. Outer whitespace is trimmed. Whitespace between runs can remain.
- Paths resolve Map keys and public JavaBean getters. A null leaf writes a blank cell. Missing keys and null intermediate objects raise errors. Bind trusted DTOs because getters execute application code.
- Values include paths, quoted strings, decimals, `true`, `false` and `null`. Conditions accept booleans, leading `!` or one comparison using `==`, `!=`, `>`, `>=`, `<` or `<=`. Ordered comparisons require numbers. Escape XML attribute characters as `&lt;` and `&amp;`.
- Compute arithmetic, compound conditions and totals in Java or SQL. Method-call syntax, scripts and ternaries are unsupported. See section 9 for one-pass totals.

<a id="styles"></a>

## 4. Styles and selectors

Set attributes directly on `th` and `td`. They override matching SCSS properties and an explicit background wins over row banding. Use classes for shared styles.

```xml
<tr>
  <th textAlign="center" verticalAlign="center" backgroundColor="#305496"
      fontSize="14" bold="true">Region</th>
  <td textAlign="left" indent="1" italic="true" sw:value="order.region"/>
</tr>
```

`textAlign` accepts left, center or right. `verticalAlign` accepts top, center (or middle) or bottom. Use `indent` (0–250 levels) with left or right alignment. `fontSize` takes 1–409 whole points (12 or 12pt). Use true or false for `bold` and `italic`. `backgroundColor` accepts the same colors as SCSS.

```scss
/* Combine classes with class="money negative" */
.report {
    th, td { vertical-align: middle; }
    td.money {
        text-align: right;
        -excel-number-format: "#,##0.00";
        &.negative { color: #B42318; }
    }
    #note { -excel-wrap-text: true; }
    & .muted { font-style: italic; }
}
```

Use `*`, element names, `.class`, `#id`, compound selectors, whitespace descendants, comma lists, nesting and a leading `&`. Match `sw:sheet` as `sheet` and `sw:text` as `text`. Specificity compares ID, class and element counts in that order. Later declarations win ties. Assign `negative` explicitly.

| Property | Values | Inherited |
|---|---|---|
| `font-family` | Font name, optionally quoted | Yes |
| `font-size` | Integer from `1pt` to `409pt` | Yes |
| `font-weight` | `normal`, `bold` | Yes |
| `font-style` | `normal`, `italic` | Yes |
| `color` | RGB or named color | Yes |
| `background-color` | RGB or named color | No |
| `text-align` | `left`, `center`, `right` | Yes |
| `vertical-align` | `top`, `middle`, `bottom` | No |
| `indent` | 0–250 | No |
| `-excel-number-format` | Excel display code | No |
| `-excel-date-format` | Alias for the same format property | No |
| `-excel-wrap-text` | `true`, `false` | No |
| `border-color` | RGB or named color, default black | No |
| `border-style` | `thin`, `medium`, `thick`, `dashed`, `dotted`, `double`, `none` | No |

### Borders on ordinary and merged cells

One class can style both. A color alone selects a thin line. Omitting both border properties leaves the cell borderless. Merged ranges receive perimeter edges only.

```scss
.box { border-color: DodgerBlue; border-style: medium; }
```

```xml
<tr><td class="box" colspan="3" rowspan="2">Merged</td><td class="box">Regular</td></tr>
```

```java
String blue = "rgb(30, 144, 255)";
sheet.title(Cell.of("Merged title").attribute("border-color", blue), 3)
     .row(Cell.of("Regular cell").attribute("border-color", blue));
```

Fonts, rich text, backgrounds and borders accept `#1E90FF`, `rgb(30, 144, 255)` or one of 148 case-insensitive opaque CSS names such as `DodgerBlue`. Channels are integers from 0 to 255. No indexed palette is required.

Apply backgrounds to actual cells such as `thead th`. Wrapping does not calculate row height. The parser supports a subset of SCSS without variables, functions, imports, pseudo-classes, child combinators, `!important`, inline `style`, Flexbox or Grid. `attribute()` accepts the listed properties, not arbitrary XML.

<a id="rich"></a>

## 5. Rich text

```java
RichText status = RichText.create()
    .append("Status: ")
    .append("Overdue", f -> f.family("Arial").bold().fontSize(14).color("#C00000"))
    .append(" Please review", f -> f.italic().attribute("color", "#154CAB"));
sheet.row(Cell.of(status).attribute("background-color", "#FFF2CC"));
```

Bind a `RichText` with `bind("status", status)` and `<td sw:value="status"/>`, or combine runs directly in a template.

```xml
<td>Overdue <span class="warn"><sw:out value="item.days"/> days</span>, please review</td>
```

Nested spans support font family, size, bold, italic and text color. Background, alignment and number format apply to the cell. XLSX writes inline runs in all modes. [XLSB](#xlsb) shares rich strings across the workbook.

<a id="format"></a>

## 6. Numbers, dates and times

```java
sheet.row(
    Cell.of(new BigDecimal("12345.678")).numberFormat("#,##0.00"),
    Cell.of(0.125).numberFormat("0.00%"),
    Cell.of(LocalDate.of(2026, 12, 18)).dateFormat("dd/mm/yyyy"),
    Cell.of(java.time.LocalTime.NOON).dateFormat("hh:mm:ss")
);
```

| Input | Excel format code | Typical display |
|---|---|---|
| `12345.678` | `#,##0.00` | 12,345.68 |
| `0.125` | `0.00%` | 12.50% |
| `42` | `000000` | 000042 |
| `-20` | `#,##0.00;[Red](#,##0.00);"-"` | Red (20.00), dash for zero |
| `LocalDate` | `dd/mm/yyyy` | 18/12/2026 |
| `LocalDateTime` | `yyyy-mm-dd hh:mm:ss.000` | 2026-12-18 09:30:45.123 |

- Use Excel codes. `mm` means minutes after hours or before seconds and months in dates. Display depends on locale. Quote SCSS codes containing semicolons.
- `numberFormat` and `dateFormat` set the same property. The last call wins. XML `format` overrides stylesheet rules, which override defaults. The writer does not validate the full format grammar.
- Defaults are `yyyy-mm-dd`, `hh:mm:ss` and `yyyy-mm-dd hh:mm:ss`. Supported types include `LocalDate`, `LocalTime`, `LocalDateTime`, `java.sql.Date`, `java.sql.Time` and `java.util.Date`. The last uses the JVM default time zone. Convert zoned timestamps to the report's local time before binding.
- Dates use Excel's 1900 system for years 1900–9999. Formatting preserves numeric values and does not parse text into dates. Booleans remain booleans. Characters, strings and enums are text. A leading `=` never creates a formula.
- Numbers exceeding 15 significant digits raise an error. Bind long identifiers, leading-zero codes and exact high-precision decimals as strings.

<a id="sheet"></a>

## 7. Sheet settings and document properties

```java
book.property("Warehouse", "Finance");
Sheet sheet = book.sheet("Details")
    .width(16, 24, 18)
    .freeze(1, 2)
    .showGridLines(false);
sheet.row("ID", "Customer", "Amount");
sheet.row("001", "A", 100);
sheet.ignoreErrors("A2:A1048576", IgnoredError.NUMBER_STORED_AS_TEXT);
sheet.ignoreErrors("C2", IgnoredError.FORMULA, IgnoredError.EVAL_ERROR);
```

- `freeze(columns, rows)` takes columns first. `freezeTopRow()` freezes the first row, `freezeTopRow(3)` freezes three and `freezeTopRow(0)` clears the row freeze. All three preserve frozen columns. Omit unused freeze directions in XML.
- `hideGridLines()` is equivalent to `showGridLines(false)`. Set widths, gridlines and panes before the first row, including title rows.
- `property(name, value)` stores string metadata. Both builders accept it. A template property overrides an identically named Java property. Avoid names differing only in case and never store secrets here.

### Choose the opening sheet and hide tabs

Configure each tab before its first row. At least one sheet must be visible. Select at most one visible sheet across Java and appended templates. Without an explicit selection the first visible sheet opens.

```java
book.sheet("Cover").row("Orders");
book.sheet("Summary").active().row("Total", 42);
book.sheet("Lookup").hidden().row("North");
book.sheet("Config").veryHidden().row("Version", 1);
```

```xml
<sw:workbook xmlns:sw="urn:sheetweave">
  <sw:sheet name="Cover"><sw:text>Orders</sw:text></sw:sheet>
  <sw:sheet name="Summary" active="true"><sw:text>Total</sw:text></sw:sheet>
  <sw:sheet name="Lookup" visibility="hidden"/>
  <sw:sheet name="Config" visibility="veryHidden"/>
</sw:workbook>
```

Use `hidden` for a tab users can unhide in Excel. Use `veryHidden` to omit it from Excel’s Unhide dialog. Both retain the data. In a LibreOffice XLSB-to-XLSX conversion test, `veryHidden` became `hidden`.

### Keep widths beside header labels

Move each Header or th together with its width when reordering columns. Omit a width to keep the existing or default column size.

```java
Header[] columns = {
    Header.of("ID", 12),
    Header.of("Customer", 28),
    Header.pixels("Status", 100),
    Header.raw("Date", 16),
    Header.of("Notes")
};
book.sheet("Orders").freezeTopRow(2)
    .title("Orders", columns.length)
    .header(columns)
    .row("001", "Alice", "Open", LocalDate.now(), "Review");
```

```xml
<table>
  <tr>
    <th width="12">ID</th>
    <th width="28">Customer</th>
    <th width-pixels="100">Status</th>
    <th width-raw="16">Date</th>
    <th>Notes</th>
  </tr>
</table>
```

Call `sheet.header(Header.of("ID", 12), Header.of("Name", 28))` directly or pass an array. Headers default to bold. Use `sheet.header(styleMap, columns)` for a custom row style. Write the header first or after one title row. In XML declare widths on static th elements before loop rows. Row spans reserve columns. A colspan width applies to each covered column, so set widths on leaf headers for different sizes. Conflicting widths on one physical column raise an error. Data still follows argument order.

### Column widths

| Java | XML sheet attribute | Unit |
|---|---|---|
| `width(12, 20)` | `widths="12,20"` | Target display characters, above 0 through 254.29 |
| `widthPixels(89, 145)` | `widths-pixels="89,145"` | Total integer pixels including padding, 1–1785 |
| `widthRaw(12, 20)` | `widths-raw="12,20"` | Unmodified OOXML width, above 0 through 255 |

Java calls append columns. For example, `sheet.width(12).widthPixels(100).widthRaw(12)` configures A, B and C. XML accepts one width unit per sheet.

The model assumes Calibri 11 pt, 96 DPI, 100% zoom and a maximum digit width of 7 pixels. It uses [Microsoft's width formula](https://learn.microsoft.com/en-us/dotnet/api/documentformat.openxml.spreadsheet.column?view=openxml-3.0.1) with 5 pixels of padding and estimates sub-character widths at 12 pixels per character. It rounds up to the next representable two-decimal display value. A target of 12 gives 89 pixels, while 12.01 gives 90 pixels and approximately 12.14 displayed characters. Widths beyond the writer's raw limit of 255 are rejected. Fonts, clients and display settings may change the result.

### Ignore Excel warnings

Call `sheet.ignoreErrors()` or place `<sw:ignore-error/>` inside a sheet to suppress all nine background checks across the current sheet (`A1:XFD1048576`). This writes one rule in XLSX or XLSB. It leaves values and visible errors such as `#DIV/0!` unchanged. Other sheets keep their own settings.

For selective checks, supply both range and type before switching sheets. Repeated calls on the same range combine checks. Prefer a single range over thousands of references. XML accepts one check per declaration, for example `<sw:ignore-error range="A2:A100" type="numberStoredAsText"/>`.

| Java `IgnoredError` | XML `type` | Check |
|---|---|---|
| `NUMBER_STORED_AS_TEXT` | `numberStoredAsText` | Numeric text |
| `TWO_DIGIT_TEXT_YEAR` | `twoDigitTextYear` | Two-digit year |
| `EVAL_ERROR` | `evalError` | Evaluation error |
| `FORMULA` | `formula` | Inconsistent formula |
| `FORMULA_RANGE` | `formulaRange` | Omitted adjacent cells |
| `UNLOCKED_FORMULA` | `unlockedFormula` | Unlocked formula |
| `EMPTY_CELL_REFERENCE` | `emptyCellReference` | Reference to a blank cell |
| `LIST_DATA_VALIDATION` | `listDataValidation` | List validation |
| `CALCULATED_COLUMN` | `calculatedColumn` | Inconsistent calculated column |

These flags control Excel indicators only. They do not fix data or suppress Java exceptions. Structured Excel tables are unsupported.

<a id="links"></a>

## Formulas and links

See [CellReport.java](examples/CellReport.java) / [XmlLinkReport.java](examples/XmlLinkReport.java). The first statement assumes the first row of a new sheet named Orders. In XML, bind the same Cell objects with `<td sw:value="item.link"/>` or a detail field.

```java
sheet.row(3, 12.5, Cell.formula("A1*B1", 37.5).numberFormat("0.00"));
sheet.row(Cell.link("https://example.org/orders/42", "View order"));
sheet.row(Cell.nativeLink("#Orders!A1", RichText.create()
    .append("Back to ", f -> f.color("black")).append("Orders", f -> f.bold())));

Details<Order> layout = Details.<Order>create()
    .column("ID", 16, Order::getId)
    .column("View", 22, o -> Cell.link(o.getUrl(), "View order"));
```

- `Cell.link(url, label)` and `Cell.link(url)` write a HYPERLINK formula with cached display text. `Cell.formulaLink` is the explicit equivalent. These write directly into the row and do not consume native hyperlink records. The helper limits each literal to 255 UTF-16 units and rejects longer strings without silently switching formats.
- Only `Cell.nativeLink` creates a native hyperlink. The display label may be a String or RichText. The whole cell is clickable. A sheet holds up to 65,530 native links. The writer deflates the per-sheet metadata until the sheet closes. Its memory cost depends on the compressed addresses. Unique rich text also grows the XLSB shared string table.
- Both helpers accept HTTP(S), mailto and internal addresses such as `#Order List!A1`. Validate destinations against your application policy. In large exports prefer the default and test recalculation and navigation in the target client. Generating over 65,530 formulas does not guarantee all clients can use them.
- `Cell.formula(expression)` accepts a trusted Excel expression with an optional leading equals sign. Use English names and comma separators. Never concatenate untrusted text into formulas. Ordinary strings stay literal. There is no calculation engine. Pass a number, boolean or string as the second argument for cached results. Without it XLSX omits the result and XLSB uses a numeric zero pending recalculation.
- XLSX passes formula text through without checking Excel syntax. XLSB compiles a subset with local A1 references, ranges, numbers, quoted strings, booleans, arithmetic, comparisons, concatenation and COUNT, IF, SUM, AVERAGE, MIN, MAX, ABS, ROUND, AND, OR, NOT and HYPERLINK. Unsupported XLSB syntax raises an exception. Cross-sheet formula references are outside this subset. Internal link targets work in both formats.

### XML links

[XmlLinkReport.java](examples/XmlLinkReport.java) binds ordinary data to [Report.sw.xml](examples/links/Report.sw.xml). No Cell or link getter is required in the DTO.

```xml
<sw:workbook xmlns:sw="urn:sheetweave">
  <sw:sheet name="Summary">
    <table>
      <tr><th><a href="#Orders!A1">Orders</a></th></tr>
      <tr sw:each="o : summary">
        <td><a sw:href="o.url">View</a></td>
        <td><a sw:href="o.url" sw:value="o.name"/></td>
        <td><a sw:href="o.url" type="native">View <span class="bold">order</span></a></td>
      </tr>
    </table>
  </sw:sheet>
  <sw:sheet name="Orders">
    <sw:details data="orders">
      <sw:column header="Order" field="name" href="url" width="24"/>
      <sw:column header="Tracking" field="name" width="24"
                 href-template="https://example.org/orders/{id}?region={region}"/>
    </sw:details>
  </sw:sheet>
</sw:workbook>
```

- Put one unprefixed `a` in a td, th or sw:text. It occupies the entire cell. Choose one destination. `href` is literal, `sw:href` reads a scoped path, and `href-template` substitutes paths such as `{o.id}`. Use label content or `sw:value`, never both.
- In `sw:column`, `field` supplies the label and `href` reads the URL field relative to the record. Placeholders are record-relative too. Both support nested paths. Supply a raw value for each placeholder. SheetWeave percent-encodes each substitution as UTF-8, leaving URL delimiters in the template intact. Use `&amp;` between query parameters. A null substitution fails. Supply already valid URLs for direct href fields.
- Both forms default to `type="formula"`. Only `type="native"` accepts rich text. A null or empty direct address leaves plain label text. An omitted or empty label uses the destination. Missing fields fail. The XSD validates elements, paths and link types. Compilation checks conflicting attributes and whole-cell placement.

<a id="dropdowns"></a>

## Dropdown lists and error messages

[DropdownReport.java](examples/DropdownReport.java) demonstrates two alternatives. Choose a target range once, outside the data loop. Use `dropdownColumn("B", status)` for all of B, or start at row 2 to skip a header. For a generated table, attach the rule to the column instead. The writer discovers the exact body range in one pass and skips empty bodies.

```java
Dropdown status = Dropdown.of("Pending", "Shipped", "Delivered")
    .shared().error("Invalid status", "Select a status from the list.");
sheet.dropdownColumn("B", 2, status)
     .dropdown("D2:D500", status);
```

```java
Details<Order> columns = Details.<Order>create()
    .column("Order ID", 18, Order::getId)
    .column("Status", 20, Order::getStatus).dropdown(status).unlocked();
sheet.protect().blocks(columns.rows(orders));
```

```xml
<sw:workbook xmlns:sw="urn:sheetweave">
  <sw:sheet name="Orders">
    <sw:dropdown range="D2:D1048576" options="statuses"/>
    <sw:details data="orders">
      <sw:column header="Order ID" field="id" width="18"/>
      <sw:column header="Status" field="status" dropdown="statuses" width="20"/>
    </sw:details>
  </sw:sheet>
</sw:workbook>
```

- Bind the XML example with `.bind("statuses", status).bind("orders", orders)`. A String array or Iterable of strings also works. Prefer a single immutable Dropdown to avoid rebuilding option lists, especially with single-use sources.
- One rule can cover multiple ranges. Equal unconditional rules are grouped within a sheet. Use disjoint targets. Up to 1,024 separate ranges per rule and 32,767 nonempty strings per source are supported. Use `.allowBlank(false)` to turn off Excel's Ignore blank option. Invalid typed input triggers a Stop alert. Custom title and message lengths are limited to 32 and 225 UTF-16 units. Existing values, imports and pasted data need separate business validation.
- Short, simple XLSX lists are inline. Lists exceeding 255 characters including separators, or containing commas, quotes, semicolons or line breaks, use named ranges. XLSB and `.shared()` always use references. Equal shared options in the same order are stored once per workbook, even with different error messages. When needed, the writer appends one `veryHidden` sheet at close. A user-supplied `Dropdown.fromRange` keeps the source sheet’s visibility. Hiding does not provide confidentiality.
- Already have a list? `Dropdown.fromRange("Catalog", "A2:A20")` references an existing row or column, even on a later sheet. An unconditional reference needs no extra sheet. Supply A1 coordinates without dollar signs and omit headers.
- Validation does not unlock protected cells. Opt in using `Cell.of(value).unlocked()`, `Details.unlocked()` or SCSS `-excel-locked: false`. This only affects cells actually written. A whole-column rule alone does not make unused locked rows editable.

<a id="rules"></a>

## Linked fields without macros

Run [RulesReport.java](examples/RulesReport.java) for both XLSX and XLSB. Row 3 starts with No in B3, so C3 and D3 are gray. The owner list switches to a blank source. Typing notes raises a Stop alert. Select Yes to restore the list and allow notes.

```java
Dropdown owners = Dropdown.of("Alex", "Sam");
sheet.dropdown("B2:B4", Dropdown.of("Yes", "No"));
sheet.dropdown("C2:C4", owners.enabledWhen("$B2=\"Yes\""));
sheet.validation("D2:D4").formula("$B2=\"Yes\"")
    .error("Notes disabled", "Set Required? to Yes before entering notes.");
sheet.conditionalFormat("C2:D4").when("$B2=\"No\"")
    .background("#E7E6E6").color("#777777");
```

Bind `choices` and `owners` in the [XML template](examples/rules/Report.sw.xml). Use a dedicated class in the [stylesheet](examples/rules/Report.scss).

```xml
<sw:dropdown range="B2:B4" options="choices"/>
<sw:dropdown range="C2:C4" options="owners" enabledWhen='$B2="Yes"'/>
<sw:validation range="D2:D4" formula='$B2="Yes"' errorTitle="Notes disabled"
               errorMessage="Set Required? to Yes before entering notes."/>
<sw:conditional-format range="C2:D4" formula='$B2="No"' class="disabled"/>
```

```scss
.disabled { background-color: #E7E6E6; color: #777777; }
```

Write trusted Excel formulas relative to the upper left of the range. `$B2` fixes column B and follows each row. A leading `=` is optional. Use English function names, comma separators and the supported XLSB formula subset for portable output. Each range is one rule regardless of row count.

- Conditional formatting changes only background and font colors. Earlier rules have higher priority. A custom validation formula must return true to allow entry. `allowBlank` defaults to false on custom rules.
- `enabledWhen` returns an immutable list with Ignore blank off. Excel uses `IF` to choose a named range or a blank cell on the `veryHidden` helper sheet. Keep list and custom validations disjoint. Conditional formatting can overlap either.
- For static protection use `sheet.protect().selectLockedCells(false)` or `protect="true" selectLockedCells="false"`. Unlock inputs explicitly. Changing B does not lock cells, hide the arrow or erase previous values. Check pasted and imported data in the application.
- LibreOffice retained the dependent list on import but dropped it when re-saving as XLSX in our test. Test the target client before redistributing edited files.

<a id="protection"></a>

## File encryption, worksheet protection and AutoFilter

Use separate passwords. File encryption requires a password to open the workbook. Sheet protection prevents accidental editing and provides no confidentiality. Keep secrets outside source files, XML and logs. Use a trusted template because it can read bound values. See [ProtectedReport.java](examples/ProtectedReport.java).

```java
ExcelFormat.XLSX.writeEncrypted(out, openPassword, tempDir, book -> {
    Sheet sheet = book.sheet("Orders")
        .freezeTopRow().protect(editPassword).autoFilter();
    sheet.row("Order ID", "Warehouse");
    sheet.row("ORD-001", "North");
    sheet.row("ORD-002", "South");
});
```

```xml
<sw:workbook xmlns:sw="urn:sheetweave">
  <sw:sheet name="Orders" protect-with="editKey" auto-filter="true">
    <sw:details data="orders">
      <sw:column header="Order ID" field="id" width="20"/>
      <sw:column header="Warehouse" field="warehouse" width="24"/>
    </sw:details>
  </sw:sheet>
</sw:workbook>
```

```java
plan.render().format(ExcelFormat.XLSB).encrypt(openPassword)
    .mode(SheetWeave.Mode.STREAMING).tempDirectory(tempDir)
    .bind("editKey", editPassword).bind("orders", orders).writeTo(out);
```

- Both formats support all three options independently. For plain output, call `book.sheet("Orders").protect(editPassword).autoFilter()` on a normal writer. For protection without a password use `protect()` or `protect="true"`. Pass passwords at render time, using 1–255 UTF-16 units. The optional directory is a Java `Path`. The callback leaves the destination open.
- The filter and protection can be declared in either order before leaving the sheet. A protected sheet permits changing the existing filter criteria. Excel disallows adding or removing the filter itself while protected. Sorting stays restricted.
- `autoFilter()` or `auto-filter="true"` covers the written rectangle starting at the first populated row. Empty sheets skip the automatic range. Use `autoFilter(3)` or `filter-header="3"` for a title above the header. These include the final row. To exclude totals or adjacent tables use `autoFilter("A3:D100")` or `auto-filter="A3:D100"`. One filter per sheet.
- Encryption uses Office Agile AES-256 and HMAC-SHA512 via JCE. Use a JRE with AES-256 enabled. CFB v3 limits the complete encrypted file to less than 2 GiB. Failures never fall back to plain output.
- **Encrypted output overrides direct delivery.** The source is read once. The length and integrity tag must be known before sending the file. Memory mode holds ciphertext in memory. Encrypted streaming and the Java callback use a temporary ciphertext file. Use a private directory. Cleanup runs on success and failure. Staging also stores the final encrypted file. Close a returned stage handle. Large encrypted XLSB exports outside memory mode use the streaming writer, so declare the exact used range if your reader needs dimensions.

<a id="output"></a>

## 8. Output modes and temporary files

For both Java and XML, `mode(...)` selects delivery for `writeTo(out)`. All modes share the same compression engine.

| Mode | First destination write | Resources and use |
|---|---|---|
| `MEMORY` | After generation | Compressed bytes and possible copies on heap. Suitable for small attachments |
| `STREAMING` (default) | During generation, subject to buffering | No engine temp files unless encrypted. Suitable for direct file or HTTP output |
| `TEMP_FILE` | After successful staging | Disk space for the compressed file and possible XLSB row staging. Generation failures leave the destination untouched |

Use these alternatives independently. Obtain a fresh one-pass source for each export.

```java
byte[] attachment = report.build(); // Always materializes in memory

report.mode(SheetWeave.Mode.STREAMING).writeTo(output);

report.mode(SheetWeave.Mode.TEMP_FILE)
    .tempDirectory(Paths.get("/data/sheetweave/instance-1"))
    .writeTo(output);
```

The caller owns the stream. Direct output can leave partial bytes after a failure. Staging cannot prevent a transfer from failing midway.

**Local paths.** `writeTo(Paths.get("reports/orders.xlsb"))` creates missing parent directories. The extension must be `.xlsx` or `.xlsb` and agree with any explicit format. The writer generates a sibling temporary file and replaces the destination after successful generation. It requests an atomic move with a regular replacement fallback where unavailable. A failed render leaves an existing file intact. `tempDirectory(...)` sets the location for auxiliary spools or `stage()`. The publication file always stays next to its destination.

### Separate generation and transfer

`stage()` always writes a temporary file. The caller owns the returned handle and can obtain the exact size before downloading.

```java
try (TempWorkbook file = report.tempDirectory(dir).stage()) {
    long bytes = file.size();
    file.writeTo(output);
}
```

For direct Java rows, close the writer inside the `TempWorkbook.generate` callback.

```java
try (TempWorkbook file = TempWorkbook.generate(dir, stream -> {
    try (XlsxWriter book = new XlsxWriter(stream)) {
        book.sheet("Details").row("ID", "Status").row("001", "Open");
    }
})) {
    file.writeTo(output);
}
```

### Cleanup and recovery

- The default is the JVM temp directory. Missing custom directories are created. Temporary files use unique `sheetweave-*.xlsx.part` or `sheetweave-*.xlsb.part` names. Restrict directory access and budget disk space for concurrent exports.
- `TEMP_FILE` with `writeTo` attempts deletion after successful or failed copying. An exception during generation, including cancellation, triggers cleanup. Close handles returned by `stage()` and `generate()` yourself.
- Deletion failures are logged and propagated. Inspect `getSuppressed()` when another error is primary. Interrupting a thread alone does not guarantee prompt cancellation.
- A process crash can leave files behind. Run recovery **only at startup in a private directory with no active users**. It checks modification times and cannot detect live exports. Give each instance a separate directory. Avoid sweeping a shared system temp directory.

```java
Path dir = Files.createDirectories(Paths.get("/data/sheetweave/instance-1"));
int removed = TempWorkbook.cleanupBefore(dir,
    java.time.Instant.now().minus(java.time.Duration.ofDays(1)));
```

<a id="large"></a>

## 9. Database cursors, HTTP downloads and sheet rotation

### 9.1 MyBatis Cursor and Spring

These integration snippets assume your application provides Spring, MyBatis, Servlet APIs, a mapper and an order DTO with public getters for `id`, `date` and `amount`. Call the service through the Spring proxy and keep the download outside the database transaction.

Consume the cursor inside the service. The finally block attempts cleanup if closing the cursor fails after staging.

```java
@Transactional(readOnly = true)
public TempWorkbook generateReport() throws IOException {
    TempWorkbook ready = null;
    try {
        try (Cursor<OrderDTO> cursor = mapper.export()) {
            ready = Details.<OrderDTO>create()
                .column("ID", 18, OrderDTO::getId)
                .column("Date", 14, OrderDTO::getDate).date()
                .column("Amount", 16, OrderDTO::getAmount).decimal()
                .export("Orders", cursor)
                .tempDirectory(Paths.get("/data/sheetweave/instance-1"))
                .stage();
        }
        TempWorkbook result = ready;
        ready = null;
        return result;
    } finally {
        if (ready != null) ready.close();
    }
}
```

The controller owns the returned handle. If a transaction interceptor fails after the method returns, the controller might never receive it. Keep startup recovery enabled for that case.

```java
public void download(HttpServletResponse response) throws IOException {
    try (TempWorkbook file = service.generateReport()) {
        response.setContentType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=orders.xlsx");
        response.setContentLengthLong(file.size());
        file.writeTo(response.getOutputStream());
    }
}
```

For direct streaming, set response headers first, omit the unknown content length and call `report.mode(SheetWeave.Mode.STREAMING).writeTo(response.getOutputStream())` inside the open cursor transaction. A slow download can hold the connection longer.

- Bind a cursor to one loop only. Do not count by traversing it or reuse it across `build()` and `writeTo()`.
- Count before opening the cursor or accumulate totals during export. Another query on the same connection may cause the driver to buffer unread results.
- Test with realistic row sizes and concurrency. Driver buffers, application collections and downstream HTTP buffering affect memory independently.

### 9.2 Repeat headers, customize each page and count once

Use the following method with an `Iterable<String>` of IDs. Every page has the same header. The custom setup replaces the default freeze and filter settings, so request both explicitly if needed.

```java
static void exportIds(Iterable<String> ids, OutputStream out) throws IOException {
    Details<String> layout = Details.<String>create().column("ID", 28, id -> id).striped().borders("#94A8BC");
    SheetWeave.workbook(book -> {
        long total = book.details("Data", layout, ids, 500_000,
            page -> page.freezeTopRow().autoFilter().hideGridLines()
                .ignoreErrors("A2:A500001", IgnoredError.NUMBER_STORED_AS_TEXT));
        book.sheet("Summary").header("Metric", "Value").row("Total rows", total);
    }).writeTo(out);
}
```

The first sheet keeps its name. Later pages use `Data 2`, `Data 3` and so on, shortening the base when necessary. Names must be unique ignoring case. Each page reserves one header row. The page size must be 1–1,048,575. A setup callback must not write rows. Empty input creates a header only. Exact multiples leave no trailing empty page. Body dropdowns and alternating colors restart on each page.

Automatic rotation applies to `Details.export` and `WorkbookWriter.details`. XML blocks, `Sheet.details` and custom loops stay on their current sheet. Include titles, headers, spans, spacers and footers in that sheet's row budget.

<a id="limits"></a>

## 10. Limits and troubleshooting

| Resource | Current behavior |
|---|---|
| Sheet | 1,048,576 rows and 16,384 columns through XFD |
| Sheet name | 1–31 characters, unique ignoring case. Avoid `[ ] : * ? / \` and leading or trailing apostrophes |
| Cell text | 32,767 UTF-16 units across all runs |
| Workbook styles | Up to 10,000 styles, 512 fonts and 200 custom formats including generated styles |
| Merges | Up to 100,000 ranges per sheet. Each template table merge covers at most 1,000,000 cells |
| Layout | Values go in the top-left cell. Borders follow the perimeter. No nested or side-by-side tables |
| Streaming memory | Current row, active spans, template DOM, model, styles, sheet names, merge references and ignored ranges remain in memory |
| Concurrency | Create separate builders, writers and cursors per task. Flushed rows cannot be edited |

| Symptom | What to check |
|---|---|
| `Invalid XML template` | Inspect the line and column, namespaces, closing tags, attribute placement and XML escaping |
| `Missing sheetweave.xsd` | Ensure the schema is at the JAR root. Copy resources when compiling manually |
| `Unknown property` | Verify binding names, Map keys and public getters. Missing keys differ from null values |
| IDs lose zeros or display in scientific notation | Retrieve and bind strings. Optionally suppress numeric-text warnings |
| Amounts ignore formatting | Bind a number with `sw:value` and apply the style directly to the cell |
| `Overlapping rowspan/colspan` | Check whether a horizontal merge crosses a column reserved by an earlier row |
| Incomplete download | Check writer closure, client connectivity and server exceptions. Discard partial output and retry with fresh data |
| Export exception | Template, style and data errors usually raise `SheetWeaveException`. I/O may raise `IOException` or `UncheckedIOException`. Preserve the cause |

## Development and license

- [XML schema](src/main/resources/sheetweave.xsd) · [Architecture](docs/architecture.md) · [Contributing](CONTRIBUTING.md)
- [Workbook tests](src/test/java/io/github/chrislee0/sheetweave/SheetWeaveTest.java) · [Stylesheet tests](src/test/java/io/github/chrislee0/sheetweave/StylesheetTest.java)
- [MIT License](LICENSE)
