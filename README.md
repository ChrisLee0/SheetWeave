# SheetWeave

[简体中文](README.zh-CN.md) · [API](docs/API.md) · [Examples](examples/README.md) · [AI guide](docs/SheetWeave-AI-Guide.md) · [Measurements](benchmarks/README.md)

Generate XLSX and XLSB on Java 8+ with the JDK alone. Compose reports using Java functions returning sheet and row components. The writer pulls records once and emits rows in order. Use `mvn clean install` to install `io.github.doc-weave-kit:sheetweave:0.1.0-SNAPSHOT` locally.

## Share styles across reports

Keep immutable constants in [ReportStyles.java](examples/ReportStyles.java). Use `cell(value).style(BASE)` or `field("Name", String::toString).headerStyle(HEADER).style(BASE).width("35mm")`. [SharedStyleReport.java](examples/SharedStyleReport.java) writes two independent files with these styles.

```java
public static final Style BASE = style().font("Arial").fontSize(11);
public static final Style HEADER = BASE.derive().bold().center()
    .background("#17365D").color("#FFFFFF");
```

## A report in Java

```java
import io.github.chrislee0.sheetweave.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import java.nio.file.Paths;
import java.util.Arrays;

class Report {
    static RowBlock title(String value) {
        return row(cell(value).span(2).style(style().bold(true))).height(24);
    }

    public static void main(String[] args) throws Exception {
        workbook(sheet("Details", title("People"),
            dataTable(Arrays.asList("Kai", "Taylor"),
                field("Owner Name", String::toString).id("owner").width(45),
                field("Length", String::length).right()),
            when(args.length > 0, () -> row("Draft"))).freeze(0, 2))
            .columnProfiles(ColumnProfile.load("examples/global.ini"))
            .write(Paths.get("target/people.xlsx"));
    }
}
```

Each field may override the defaults loaded from [global.ini](examples/global.ini). Profile matching happens once per table, before reading its data. Preserving Java value types allows Excel to sort and format dates and numbers.

## A large cursor

```java
Iterable<Integer> ids = () -> java.util.stream.IntStream.range(0, 2000001).iterator();
java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
ExportStats result = workbook(pagedSheet("Data", 1000000, ids,
        field("ID", (Integer i) -> i).width(16),
        field("Label", (Integer i) -> "Item " + i).width(24))
        .freezeHeader().autoFilter())
    .cancellationCheck(() -> {
        if (stop.get()) throw new java.util.concurrent.CancellationException();
    }).write(Paths.get("target/data.xlsx"));
```

Use a live cursor inside its transaction and close it yourself. The page limit counts data rows. The example writes three sheets with repeated headers. Fixed columns stream directly. Sampling stores a capped prefix of extracted values. Keep the number of styles, merges, links, sheets and XLSB rich strings bounded. Avoid `build()` and MEMORY for large jobs.

## Stream styled tables

Pass an open `Iterable<T>`, `Iterator<T>` or Java 8 `Stream<T>` to `pagedSheet`. The example uses the constants above and a caller-owned OutputStream. `write(outputStream)` defaults to STREAMING. The writer consumes records once and repeats the header after the data row limit. Use `dataTable` for one sheet. See [StreamingStyleReport.java](examples/StreamingStyleReport.java) for generated month columns and both encoders.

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

## Themes and page components

Start with XLSX for reports people open in office applications. See [ThemeReport](examples/ThemeReport.java) for shared roles, local overrides, fixed widths and hidden columns.

```java
Theme company = theme()
    .body(style().font("Arial").fontSize(11))
    .header(style().background("#17365D").color("white"))
    .role("amount", style().decimal(2).right());

workbook(pagedSheet("Sales", 1_000_000, java.util.Arrays.asList(1, 2, 3),
    field("Amount", (Integer n) -> n * 12.5).role("amount").width(16))
    .pageHeader(component("title", ctx -> row("Sales / " + ctx.page)))
    .freezeHeader().autoFilter())
    .theme(company).measure().write(java.nio.file.Paths.get("sales.xlsx"));
```

Use [debug events and measurements](docs/API.md#themes-and-diagnostics) to investigate a layout. The [JDBC example](examples/JdbcStreamingReport.java) streams an open cursor. Always omit sensitive fields with `whenField` before export. Hiding a column leaves its data in the file.

## XLSX for daily review

[OfficeReport.java](examples/OfficeReport.java) demonstrates a linked contents sheet, column groups, dynamic heading position, wrapped notes and row highlights. The example below uses fixed widths on every page. A zero sample budget rejects any remaining sampling request before opening that table's source.

```java
Style warning = style().background("#FFE6CE");
workbook(pagedSheet("Orders", 1_000_000, java.util.Arrays.asList(1, 2, 3),
    field("Order", Integer::intValue).width(14),
    field("Net", (Integer n) -> n * 120).id("net"),
    field("Tax", (Integer n) -> n * 12).id("tax"))
    .striped().rowStyleWhen(n -> n == 2, warning)
    .pageHeader(row("Order review"), row("Amounts in USD"))
    .columns("net", "tax").width(18).right().style(style().decimal(2)).end()
    .freezeHeader(1).autoFilter().zoom(90).focus("B4"))
    .contentsSheet("Overview").compressionLevel(3).sampleMemoryLimitMB(0)
    .write(java.nio.file.Paths.get("orders.xlsx"));
```

Recompile clients after upgrading. The typed factories now return DataTable and PagedSheet. Configure row rules before chaining general block and sheet settings. See the [API guide](docs/API.md#xlsx-review-workbooks) for precedence and XLSB differences.

## Migration

This revision removes external report templates, stylesheet parsing, schema generation and template caches. Move conditions, loops, expressions and component parameters into Java methods. Keep `Details`, `RowBlock`, `Cell`, `ExcelFormat` and direct report callbacks where useful. Only column defaults can come from INI. The workbook's native package syntax is unchanged.

See [architecture](docs/architecture.md), [contributing](CONTRIBUTING.md) and [license](LICENSE).
