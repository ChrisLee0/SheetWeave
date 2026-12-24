# SheetWeave

[English](README.md) · [中文 API](docs/API.zh-CN.md) · [示例](examples/README.md) · [性能验证](benchmarks/README.md)

使用 Java 8 及以上版本生成 XLSX、XLSB，无第三方运行时依赖。先执行 `mvn clean install`，坐标为 `io.github.doc-weave-kit:sheetweave:0.1.0-SNAPSHOT`。

## 跨报表复用样式

在 [ReportStyles.java](examples/ReportStyles.java) 中定义不可变常量，使用 `cell(value).style(BASE)` 或 `field("Name", String::toString).headerStyle(HEADER).style(BASE).width("35mm")`。可运行 [SharedStyleReport.java](examples/SharedStyleReport.java) 生成两份独立的报表。

```java
public static final Style BASE = style().font("Arial").fontSize(11);
public static final Style HEADER = BASE.derive().bold().center()
    .background("#17365D").color("#FFFFFF");
```

## 函数式报表

```java
import io.github.chrislee0.sheetweave.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import java.nio.file.Paths;
import java.util.Arrays;

class Report {
    public static void main(String[] args) throws Exception {
        workbook(sheet("Details",
            row(cell("人员").span(2).style(style().bold(true))).height(24),
            dataTable(Arrays.asList("Kai", "Taylor"),
                field("Owner Name", String::toString).id("owner").width(45),
                field("Length", String::length).right()),
            when(args.length > 0, () -> row("草稿"))).freeze(0,2))
            .columnProfiles(ColumnProfile.load("examples/global.ini"))
            .write(Paths.get("target/people.xlsx"));
    }
}
```

## 大文件和取消

```java
Iterable<Integer> ids = () -> java.util.stream.IntStream.range(0, 2000001).iterator();
java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
ExportStats result = workbook(pagedSheet("明细", 1000000, ids,
        field("ID", (Integer i) -> i).width(16),
        field("名称", (Integer i) -> "项目 " + i).width(24))
        .freezeHeader().autoFilter())
    .cancellationCheck(() -> {
        if (stop.get()) throw new java.util.concurrent.CancellationException();
    }).write(Paths.get("target/data.xlsx"));
```

示例逐行生成三张表，每张重写表头，分页上限只计数据。对于 MyBatis Cursor，保持事务打开，在调用方用 try-with-resources 关闭游标。固定列直接写，自动宽度只保存有上限的样本。避免使用 `build()` 或 MEMORY 生成大文件。合并区域、样式、链接、工作表数量和 XLSB 富文本等元数据仍会占用内存。

## 流式生成带样式的明细表

`pagedSheet` 接收 `Iterable<T>`、`Iterator<T>` 和 Java 8 的 `Stream<T>`。以下代码使用前面定义的样式及调用方提供的 OutputStream。`write(outputStream)` 默认使用 STREAMING，逐行读取数据，达到数据行上限后自动换表并重复表头。单表可用 `dataTable`。动态月份列和两种格式的完整示例见 [StreamingStyleReport.java](examples/StreamingStyleReport.java)。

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

## 主题和分页组件

面向办公软件阅读的报表优先使用 XLSX。[ThemeReport](examples/ThemeReport.java) 演示跨报表复用主题、单表覆盖、固定列宽和隐藏列。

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

通过[调试事件和阶段统计](docs/API.zh-CN.md)排查布局和性能问题。[JDBC 示例](examples/JdbcStreamingReport.java) 逐行读取游标。敏感列请用 `whenField` 从源头排除，隐藏列仍然包含原始数据。

## 便于阅读的 XLSX 报表

[OfficeReport.java](examples/OfficeReport.java) 演示目录链接、列分组、动态表头位置、备注换行和整行高亮。下面的示例在每张表使用相同的固定列宽。将采样预算设为 0 后，仍然请求采样的表会在打开数据源前报错。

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

升级后请重新编译调用方。`dataTable` 和 `pagedSheet` 现在分别返回 DataTable 和 PagedSheet。先设置行级规则，再设置通用组件和工作表属性。详见[中文 API](docs/API.zh-CN.md)。

## 迁移

旧外部模板、样式解析、模式生成和模板缓存已移除。用 Java 方法组合组件，用 Java 条件和循环处理业务逻辑。保留 `Details`、`RowBlock`、`Cell`、`ExcelFormat` 和底层写入接口。外部配置仅支持 INI 列默认值。Excel 自身的文件格式不变。
