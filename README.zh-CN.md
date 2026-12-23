# SheetWeave · 织表

[English](README.md) · **简体中文**

用 Java 8 生成 Excel `.xlsx` 和 `.xlsb` 报表。可以直接逐行写入，也可以用 XML 定义布局、用 SCSS 风格的规则设置样式。两种入口都支持两种文件格式，运行时只需要 JDK。

**0.1.0-SNAPSHOT，实验阶段。** 仅支持新建工作簿。[运行示例](examples/README.md) · [AI 业务代码指南](docs/SheetWeave-AI-Guide.md) · [架构](docs/architecture.md) · [基准测试](benchmarks/README.md)

[XML 与 SCSS 参考手册 · 标签、属性与选择器](docs/Template-Reference.zh-CN.md)

## 直接导出列表或游标

把表头、宽度、取值方式与格式写在一起。下面的 `orders` 可以是列表，也可以是只能遍历一次的 `Iterable<Order>`。完整程序见 [QuickStart.java](examples/QuickStart.java)。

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

文件路径后缀决定 XLSX 或 XLSB。默认每张表最多写 100 万条数据，自动重复表头、冻结首行并开启筛选。要直接下载，先设置响应头，再把最后一行改成 `.format(ExcelFormat.XLSX).writeTo(response.getOutputStream());`。

**从旧版迁移**　工作表类型改为顶层 `io.github.chrislee0.sheetweave.Sheet`，回调类型改为 `WorkbookExport.Report`，需要重新编译。Java 和 XML 的 `writeTo(OutputStream)` 现在都默认流式输出。如果要等生成完成后再发送，可以显式用 `.mode(SheetWeave.Mode.MEMORY)`，或先调用 `.stage()` 落盘。大文件请留意 [XLSB 数据范围](#xlsb)。

## 按需求查找

| 我想做什么 | 从这里开始 |
|---|---|
| 公式、公式链接与原生对象链接 | [公式与链接](#links) |
| 整列下拉框、选项复用与错误消息 | [下拉框](#dropdowns) |
| 按行灰显、限制输入和联动下拉 | [字段联动](#rules) |
| 打开密码、工作表锁定与筛选 | [保护与筛选](#protection) |
| 一次声明表头与字段、隔行配色 | [明细表](#details) |
| 纵向组合、横向协同、组件参数与插槽 | [组件](#components) |
| 生成二进制 Excel 或直接下载 | [XLSB](#xlsb) |
| 几行代码导出列表、多张工作表 | [Java 快速开始](#java-start) |
| 固定表头、动态明细、条件文本、合并和表尾 | [完整模板示例](#template) |
| 查询标签、表达式和循环变量 | [模板语法](#grammar) |
| 设置颜色、字体、富文本、金额和日期 | [样式](#styles) · [富文本](#rich) · [数字与时间](#format) |
| 冻结窗格、隐藏网格、忽略绿色提示 | [工作表设置](#sheet) |
| 返回字节、直接下载、先落盘再下载 | [输出模式](#output) |
| MyBatis 游标、Spring 事务、百万行换表 | [大数据导出](#large) |
| 排查异常或查找限制 | [限制与排错](#limits) |

## 安装和运行

在包含本 README 的源码版本根目录执行。使用 JDK 8 或更新版本和 Maven 3.6.3+。JUnit 只用于测试。

```bash
mvn clean verify
mvn install
```

本地安装后，在业务项目的 `pom.xml` 中加入以下依赖。使用其他机器或 CI 构建时，也需要先安装同一版本，或将其发布到团队 Maven 仓库。

```xml
<dependency>
    <groupId>io.github.doc-weave-kit</groupId>
    <artifactId>sheetweave</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

完整清单见[示例目录](examples/README.md)。从仓库根目录运行，生成的文件在 `target/` 下。Windows 请把 Java 类路径中的分隔符 `:` 改为 `;`。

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

| 源码 | 输出文件 | 重点 |
|---|---|---|
| [QuickStart.java](examples/QuickStart.java) | `target/orders.xlsx` | 类型化列、日期、金额和跟踪链接 |
| [HybridReport.java](examples/HybridReport.java) | `target/hybrid.xlsx` | XML 汇总页和自动分页的三张 Java 明细表 |
| [SalesReport.java](examples/SalesReport.java) | `sales.xlsx` | [销售模板](examples/sales/sales.sw.xml)、[样式表](examples/sales/sales.scss)、合并表头 |
| [CellReport.java](examples/CellReport.java) | `target/cells.xlsx` | 数字格式、公式、富文本 |
| [StreamingReport.java](examples/StreamingReport.java) | `large.xlsx` 或 `large.xlsb` | 1,000,001 条数据自动换表，最后追加汇总 |
| [ComponentReport.java](examples/ComponentReport.java) | `comparison.xlsx` 和 `comparison.xlsb` | [并排报表](examples/components/Report.sw.xml)、组件 XSD、不同长度的数据源 |
| [DeliveryReport.java](examples/DeliveryReport.java) | `Delivery-Report.xlsx` / `Delivery-Report.xlsb` | [双表模板](examples/delivery/Report.sw.xml)、跨行标题、仓库汇总与 18 列交替底色明细 |

<a id="details"></a>

## 明细表与隔行配色

在工作表、组件或分栏里放入 `sw:details`。每列的标题、字段、宽度和格式只写一次。调换列的顺序时只需移动对应的 `sw:column`。完整示例见 [18 列明细](examples/delivery/Details.sw.xml) 和 [Java 数据源](examples/DeliveryReport.java)。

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

- `data` 是指向数组或 `Iterable` 的表达式。每个字段从当前 Map 或 JavaBean 读取，支持嵌套路径。空数据源仍输出表头。绑定日期或数字本身，`format` 只改变显示方式。
- 宽度可选 `width`、`width-pixels` 或 `width-raw` 之一。样式选择器沿用 `table thead tr th` 和 `table tbody tr td`。`header-class` 设置表头样式类，`class` 设置正文样式类，`align` 和 `format` 覆盖正文样式中的对应设置。
- 四个配色属性都可省略，也可以只设 `odd-background`。未指定的颜色沿用样式表，隔行设置覆盖相应的基础颜色，显式 `Cell` 属性优先。每个表独立从奇数行开始。
- 普通 `<table>` 也支持这四个属性。只有实际输出且含 `td` 的正文行参与计数，过滤掉的行、表头和表尾不计。需要多层表头、合并或行过滤时使用普通表格。
- 纯 Java 可通过方法引用定义取值逻辑。`center()`、`align(...)` 和 `format(...)` 设置最近声明的一列。`rows(...)` 固定当前配置，开始输出时才打开迭代器。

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

### 明细接口怎么选

| 写法 | 适用场景 |
|---|---|
| `layout.export("Orders", rows)` | 单个数据源自动分页。调用 `writeTo`、`build` 或 `stage` 才开始消费数据。可传第三个参数指定每页数据行数。 |
| `book.details("Orders", layout, rows)` | 在现有工作簿追加多张明细表，返回 `long` 类型的实际数据条数。可继续传每页行数和每张表的初始化回调。 |
| `sheet.details(layout, rows)` | 在当前表内追加一块明细，不自动分页或设置视图。可自行安排标题和后续内容。 |
| `layout.rows(rows)` | 生成布局快照 `RowBlock`，用于纵向或横向组合。 |
| `sheet.header("ID", "Name").rows(data)` | 直接写 `Iterable<Object[]>`。需指定宽度可改用 `Header.of(label, width)`。 |

省略宽度可用 `column(label, getter)`。`center()`、`right()`、`date()`、`dateTime()`、`decimal()`（`#,##0.00`）和 `percent()`（`0.00%`）作用于上一列。特殊需求用 `align(...)`、`format(...)`。`heights(28, 20)` 指定表头和正文行高，单位为磅。`borders("#94A8BC")` 给所有表头格和数据格添加细边框，省略时默认无边框。`striped()` 使用浅蓝和白色，`backgrounds(odd, even)` 和 `foregrounds(odd, even)` 可指定奇偶行的背景和文字颜色。

需要固定汇总页和自动分页明细时，先调用 `cover.appendTo(book, bindings)`，再调用 `book.details(...)`。完整示例见 [HybridReport.java](examples/HybridReport.java)。

<a id="components"></a>

## 组件与横向布局

同一工作表中的块默认从上到下排列。把并排的块放进 `sw:horizontal`，用 `sw:lane` 分配列。下面的模板让左侧使用 A、B 列，C 列留空，右侧使用 D、E 列。表尾紧跟较高的一侧。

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

把上面的模板保存为类路径中的 `compare.sw.xml`，并把 [List.sw.xml](examples/components/List.sw.xml) 和 [List.scss](examples/components/List.scss) 放在类路径的 `components/` 下。两个数据源可以是不同长度的数组或 `Iterable`。

```java
SheetWeave builder = SheetWeave.create()
    .componentResource("List", "components/List.sw.xml", "components/List.scss")
    .templateResource("compare.sw.xml");
CompiledTemplate report = builder.compile();

report.render().mode(SheetWeave.Mode.STREAMING).format(ExcelFormat.XLSB)
    .bind("left", leftCursor).bind("right", rightCursor).writeTo(output);
```

- **复用**　`compile()` 校验 XML、解析组件依赖、预编译表达式与样式，不读取游标。可以并发复用同一个编译结果。每次 `render()` 返回新的构建器，重新设置绑定、格式、模式和文档属性。回调必须支持并发复用。没有外部组件的模板也可直接调用 `SheetWeave.compile("report.sw.xml")`。
- **参数**　用 `.component("List", xml, scss)` 注册字符串模板。组件根元素为 `sw:component`。在 `sw:props` 下用 `<sw:prop name="label" type="String" required="true"/>` 声明参数。支持 String、Integer、Boolean、LocalDate、Iterable、Object。可选参数可以设置 `default`。普通属性传字面量，`{path}` 传动态值，动态类型在渲染时校验。标题可用 `sw:span="columns"` 指定动态跨度。
- **作用域**　组件内部使用参数及 `context.name` 访问根绑定。组件样式独立。参考 [Section.sw.xml](examples/components/Section.sw.xml) 和 [Report.sw.xml](examples/components/Report.sw.xml)。直接子块填入 `<sw:slot/>`，`<sw:fill name="footer">` 填入同名插槽。插槽沿用调用方变量与样式。组件可以嵌套，重复插槽、未知参数和循环引用会报错。
- **布局**　`columns` 是占用的物理列数，`gap` 是间隔列数，默认 0。分栏内可继续纵向或横向组合。同行采用最大行高，跨行合并计入高度。超出分栏会报错，列宽仍由整张工作表共享。每个分栏每轮最多生成一行，过滤可能消耗多条源记录。短分栏结束后保留空白。不要在两个分栏重复绑定同一个一次性游标。由调用方关闭游标，并确认 JDBC 驱动允许两个结果集同时读取，必要时使用独立连接。
- **IDE**　运行示例会把 `builder.componentSchema()` 和基础 XSD 保存到 `target/schema/`。模板用 `xsi:schemaLocation` 引用两个文件。注册内容改变后重新生成。运行时直接使用注册表生成校验规则，无需联网。
- **Java 组件**　用 `.component("Footer", (data, context) -> Collections.singletonList(new Object[]{"Source", data}).iterator())` 注册惰性行迭代器，模板中用 `<ui:Footer data="{source}"/>`。每次调用返回独立迭代器。单元格可以传 `Cell`、`RichText` 或普通值。

### 纯 Java 组合

已有的 `Sheet` 可以直接追加多个块。`leftRows` 和 `rightRows` 的类型是 `Iterable<Object[]>`。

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

## 生成 XLSB

输出到流或内存时默认使用 XLSX。调用 `.format(ExcelFormat.XLSB)` 即可复用现有 XML 模板、样式和绑定。通过 HTTP 下载时请同步设置扩展名和响应类型。下面的 `orders` 可以是只遍历一次的数据库游标。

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

Java 逐行写入也支持未知总行数。以下代码使用 `Iterable<String> ids` 和调用方提供的 `OutputStream output`。

```java
try (XlsbWriter book = new XlsbWriter(output)) {
    Sheet sheet = book.sheet("Orders").freezeTopRow()
        .header(Header.of("ID", 16), Header.of("Status", 20));
    for (String id : ids) sheet.row(id, "Open");
    sheet.ignoreErrors("A2:A1048576", IgnoredError.NUMBER_STORED_AS_TEXT);
}
```

需要运行时选择格式时，用 `try (WorkbookWriter book = format.writer(output))`。两种格式均支持多张工作表、合并边框、RGB 和 CSS 颜色、富文本、冻结、列宽、网格线、忽略错误、文档属性和日期数字格式。两个写入器都返回顶层类型 `Sheet`。

**如何选择输出模式**

- 只遍历一次，边生成边发送时，用 `STREAMING` 或 `new XlsbWriter(output)`。未加密时按批压缩写出，不创建临时文件。关闭工作簿后 ZIP 才完整。文件大小取决于数据分布。
- 某些读取器（例如 Calamine）要求工作表开头提供数据范围。大表直接输出时，未知范围会省略可选的 `BrtWsDim`。已知时，在写行前调用 `sheet.usedRange("A1:B1001")`，或者设置 `<sw:sheet name="Orders" used-range="A1:B1001">`。范围包含表头、合并区域及表尾，必须和最终写出的区域一致。范围不匹配会在结束工作表时报错。
- 行数未知且下游要求数据范围时，用 `TEMP_FILE`、`stage()` 或小文件的 `MEMORY`、`build()`。写入器会暂存压缩后的行并自动计算范围，数据源仍只读一遍。大表的 `TEMP_FILE` 在同一临时目录额外使用至多一份当前工作表的压缩行文件，结束或失败时尝试删除。
- 普通文本随行写出。XLSB 的富文本用共享字符串表保存，每种不同的文本与字体组合占用内存。百万行都含不同富文本时，优先选择 XLSX，或把统一样式移到单元格上。XLSB 字体名最长 31 个 UTF-16 代码单元，格式码最长 255 个，原始列宽向上取整到 1/256。

<a id="java-start"></a>

## 1. Java 快速开始

把下面的程序保存为 `Orders.java`。先设定列宽和冻结窗格，再按顺序追加行。创建下一张工作表时，上一张就会封存。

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
            Sheet sheet = book.sheet("订单")
                .width(16, 20, 18).freeze(1, 2).hideGridLines()
                .title("订单明细", 3)
                .styledRow(header, "编号", "日期", "金额");

            sheet.row("000123",
                Cell.of(LocalDate.of(2026, 12, 18)).dateFormat("yyyy-mm-dd"),
                Cell.of(new BigDecimal("1234.50")).numberFormat("#,##0.00"));
            sheet.row("000124", null,
                Cell.of(-20).numberFormat("#,##0.00;[Red](#,##0.00)")
                    .attribute("font-weight", "bold"));
            sheet.ignoreErrors("A3:A4", IgnoredError.NUMBER_STORED_AS_TEXT);

            book.sheet("汇总").width(20, 12).row("订单数", 2);
        }
    }
}
```

```bash
javac -encoding UTF-8 -cp target/classes Orders.java
java -cp .:target/classes Orders
```

- `title(text, span)` 从 A 列开始写一行粗体标题，跨多列时横向合并。一般的跨行合并请用 XML。
- `row(a, b, c)` 追加一行。`row()` 插入空行。只有一个空单元格时写 `row((Object) null)`，避免 Java 把 `null` 解释为整个可变参数数组。
- `styledRow(map, ...)` 为这一行的每个单元格设置基础样式。`Cell.of(value).attribute(key, value)` 只覆盖当前格的同名属性。
- `book.close()` 写完最后一行、工作簿关系和 ZIP 目录。调用方负责关闭自己的输出流。至少创建一张工作表。
- `XlsxWriter` 始终向前写。需要内存结果时传入 `ByteArrayOutputStream`，在关闭 writer 后调用 `toByteArray()`。

<a id="template"></a>

## 2. 完整模板示例

把下面两个资源放到应用的 `src/main/resources/reports/`。将 [sheetweave.xsd](src/main/resources/sheetweave.xsd) 复制到同一目录，供 IDE 补全使用。示例程序读取两条订单，生成两行表头、两行明细和一行说明。数据源换成单次遍历的 `Iterable` 也不需要预先提供行数。

### 2.1 布局文件 `orders.sw.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<sw:workbook xmlns:sw="urn:sheetweave"
             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
             xsi:schemaLocation="urn:sheetweave sheetweave.xsd">
  <sw:property name="ReportType" value="Orders"/>
  <sw:sheet name="订单" widths="10,16,18,18,22" freeze-rows="3"
            freeze-cols="2" show-grid-lines="false" class="report">
    <sw:ignore-error range="B4:B1048576" type="numberStoredAsText"/>
    <sw:text id="title" span="5" height="28">订单明细</sw:text>
    <table>
      <thead>
        <tr>
          <th rowspan="2">序号</th>
          <th rowspan="2">编号</th>
          <th colspan="3">交易信息</th>
        </tr>
        <tr><th>日期</th><th>金额</th><th>状态</th></tr>
      </thead>
      <tbody>
        <tr sw:each="order : orders" sw:index="loop" sw:if="order.visible">
          <td sw:value="loop.number"/>
          <td sw:value="order.id"/>
          <td sw:value="order.date" format="yyyy-mm-dd"/>
          <td sw:value="order.amount" class="money"/>
          <td><sw:choose><sw:when test="order.amount &lt; 0"><span class="warn">退款</span></sw:when><sw:otherwise>已收款</sw:otherwise></sw:choose></td>
        </tr>
      </tbody>
      <tfoot sw:if="showNote">
        <tr><td colspan="5">备注：<sw:out value="note"/></td></tr>
      </tfoot>
    </table>
  </sw:sheet>
</sw:workbook>
```

### 2.2 样式文件 `orders.scss`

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

### 2.3 绑定数据并输出 `TemplateOrders.java`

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
            .bind("note", "已复核")
            .mode(SheetWeave.Mode.STREAMING);

        try (OutputStream out = Files.newOutputStream(Paths.get("template-orders.xlsx"))) {
            report.writeTo(out);
        }
    }
}
```

若在仓库根目录直接试跑，把资源存入 `reports/`，再执行以下命令。类路径里的 `.` 让程序找到该目录。

```bash
javac -encoding UTF-8 -cp target/classes TemplateOrders.java
java -cp .:target/classes TemplateOrders
```

检查输出时，`A2:A3` 和 `B2:B3` 应纵向合并，`C2:E2` 应横向合并。`B4` 保留前导零，`D5` 的底层数值为 `-20`，`E5` 为红色粗体“退款”，`A6` 显示“备注：已复核”。

### 2.4 字符串、磁盘文件与预校验

`templateResource` 和 `stylesheetResource` 从类路径按 UTF-8 读取。若模板由配置服务、数据库或文件系统提供，传入内容字符串即可。以下及后续短片段沿用前面示例的导入，放在能处理 `IOException` 的方法中。

```java
String xml = new String(Files.readAllBytes(Paths.get("reports/orders.sw.xml")),
                        java.nio.charset.StandardCharsets.UTF_8);
String css = ".money { -excel-number-format: '#,##0.00'; }";
Stylesheet.parse(css);  // 单独检查样式语法
SheetWeave report = SheetWeave.create().template(xml).stylesheet(css);
report.validateTemplate();  // 不访问模型或输出文件
```

在 IntelliJ IDEA 中以 XML 打开 `.sw.xml`，在 `<tr ` 后请求属性补全，在行内输入 `<` 请求子元素补全。`xsi:schemaLocation` 的路径相对于模板。运行时使用 JAR 内的 XSD，不下载外部文件。手动编译源码时记得把 `src/main/resources` 加到类路径。

每次生成都会重新校验结构。可在部署前单独调用 `validateTemplate()`。它不会检查 DTO 字段、跨行合并冲突或最终总行数。样式表解析检查语法，属性值还会在应用到单元格时检查。

### 2.5 缓存与调试

同一个 builder 的 `compile()` 在布局不变时复用计划。每次新建 builder 或调用静态 `SheetWeave.compile(name)` 都会重新编译。服务中每份报表保留一个 `TemplateCache` 字段，首次使用才加载，后续导出只新建绑定和工作簿。

```java
private static final TemplateCache ORDERS = TemplateCache.files(
    Paths.get("reports/orders.sw.xml"), Paths.get("reports/orders.scss"));

public void export(Iterable<?> orders, Path destination) throws IOException {
    ORDERS.render().bind("orders", orders).writeTo(destination);
}
```

- `ORDERS.get()` 可在启动时预热。并发首次加载共享一次成功编译，失败后可重试。
- `ORDERS.clear()` 释放缓存引用，下次重新加载。在途导出不受影响。
- `ORDERS.debug(true)` 使每次 `get()` 或 `render()` 都重读 XML 与 SCSS。改完用 `debug(false)`，下次加载后恢复复用。已取得的计划和 builder 保持原样。
- 类路径资源可用 `TemplateCache.resources("orders.sw.xml", "orders.scss")`。调试源码目录请用 `files`，修改源码不会更新已打包的 JAR。组件见 [DeliveryReport](examples/DeliveryReport.java)，加载函数只捕获布局配置。

<a id="grammar"></a>

## 3. 模板语法

### 标签与属性速查

工作簿使用 `xmlns:sw="urn:sheetweave"`，表格和 `span` 标签不加命名空间。请闭合所有 XML 标签。布局按源文件顺序从上向下生成，每个新表格从 A 列开始。

| 标签 | 所在位置 | 属性和行为 |
|---|---|---|
| `sw:workbook` | 根节点 | 至少一张工作表 |
| `sw:property` | 所有工作表之前 | 必填 `name` 和 `value`，写入字符串文档属性 |
| `sw:sheet` | 工作簿内 | 必填 `name`，可设置 `widths` / `widths-pixels` / `widths-raw`、`freeze-cols`、`freeze-rows`、`used-range`、`show-grid-lines`, `visibility`, `active` |
| `sw:ignore-error` | 工作表内 | 必填 `range`、`type`，不占行 |
| `sw:text` | 工作表内 | 独占一行，支持 `span`、`height`、`sw:if`、`sw:value`、`format` |
| `sw:spacer` | 工作表内 | `rows` 默认 1，支持 `sw:if` |
| `table` | 工作表内 | 支持 `sw:if`，可以直接包含 `tr` |
| `thead`、`tbody`、`tfoot` | 表格内 | 支持 `sw:if`，只包含 `tr`，按书写顺序输出 |
| `tr` | 表格或表格分区内 | `height`、`sw:each`、`sw:index`、`sw:if` |
| `td`、`th` | 行内 | `rowspan`、`colspan`、`sw:value`、`format`。表头样式需自己定义 |
| `span` | 单元格、文本行、分支或其他 span 内 | 行内富文本，通过 `class` 或 `id` 设置字体 |
| `sw:out` | 文本内容中 | 必填 `value`，把值拼入文字，空值不输出 |
| `sw:choose` | 文本内容中 | 至少一个 `sw:when`，可在最后加一个 `sw:otherwise` |
| `sw:when` | 选择分支内 | 必填 `test`，只输出第一个满足条件的分支 |
| `sw:otherwise` | 选择分支末尾 | 其余情况的内容 |

表格、分区、行、单元格和文本可用 `id`、`class` 匹配样式。多个类名以空格分隔。`height` 为 1–409 的整数磅值。合并跨度默认 1。下一行会跳过已被 `rowspan` 占用的位置。表格结束后，下一块从所有跨行单元格下方开始。

```xml
<sw:text span="3" height="24" sw:value="reportTitle"/>
<sw:spacer rows="2"/>
<table sw:if="showSummary">
  <tr><th colspan="2">总额</th><td sw:value="total" format="#,##0.00"/></tr>
</table>
```

### 循环、条件和表达式

```xml
<tr sw:each="item : items" sw:index="pos" sw:if="!item.hidden">
  <td sw:value="pos.number"/>
  <td sw:value="item.customer.name"/>
  <td><sw:choose>
    <sw:when test="item.amount >= 10000">大额</sw:when>
    <sw:when test="item.amount > 0">普通</sw:when>
    <sw:otherwise>其他</sw:otherwise>
  </sw:choose></td>
</tr>
```

- `bind("items", items)` 支持 `Iterable` 和数组。对象数组和基本类型数组按需遍历，无须复制整个数组。大数据优先使用惰性 `Iterable`。循环源不能为 `null`，空集合会生成零行明细。
- `pos.index` 从 0 开始，`pos.number` 从 1 开始，`pos.first` 表示第一项，`pos.even` 表示从 1 开始的偶数项。索引在过滤之前计算。若要求可见行连续编号，先在 Java 或 SQL 中过滤。
- `sw:if` 为假时整块不占行。不能直接在 `td` 上使用它，否则列会错位。要保留列但切换内容，用 `sw:choose`。
- `sw:value` 将值按原类型写入，此时标签体必须为空。`sw:out` 用于拼接字符串，如 `<td>客户：<sw:out value="item.name"/></td>`。模板会去除整个单元格文本的首尾空白，段落之间的空白可能保留。
- 属性路径逐级访问 Map 键或公开的 JavaBean getter。已存在且值为 `null` 的末级属性生成空白格。缺失属性或中间对象为空会报错。只绑定可信 DTO，getter 会实际执行。
- 值支持 `null`、`true`、`false`、十进制数、引号字符串和属性路径。条件支持布尔值、前缀 `!` 或一次比较，如 `status == 'PAID'`、`note != null`、`amount &lt;= 0`。大小比较仅支持数字。XML 属性中小于号写成 `&lt;`，与号写成 `&amp;`。
- 不支持方法调用、脚本、算术、逻辑与或及三元表达式。合计和复杂判断应在 Java 或数据库完成。若必须边读边累加并输出表尾，见第 9 节。

<a id="styles"></a>

## 4. 样式和选择器

在 `th` 和 `td` 上直接写属性。仅覆盖指定的 SCSS 属性，背景色也优先于隔行底色。公共样式仍可用 class。

```xml
<tr>
  <th textAlign="center" verticalAlign="center" backgroundColor="#305496"
      fontSize="14" bold="true">Region</th>
  <td textAlign="left" indent="1" italic="true" sw:value="order.region"/>
</tr>
```

`textAlign` 支持 left、center、right，`verticalAlign` 支持 top、center（或 middle）、bottom。缩进 `indent` 为 0–250 级，建议配合左或右对齐。`fontSize` 为 1–409 的整数磅值（12 或 12pt）。`bold`、`italic` 可用 true 或 false，`backgroundColor` 使用 SCSS 的颜色语法。

```scss
/* 一个单元格可同时使用 class="money negative" */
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

支持 `*`、标签、`.class`、`#id`、复合选择器、空格后代选择器、逗号列表、嵌套和开头的 `&`。`sw:sheet` 在选择器中写成 `sheet`，`sw:text` 写成 `text`。按 ID 数、类数、标签数依次比较优先级，权重相同时后写的声明胜出。`negative` 需要显式指定，不会按数值自动加类。

| 属性名 | 可用值 | 从父节点继承 |
|---|---|---|
| `font-family` | 字体名，如 `"Microsoft YaHei"` | 是 |
| `font-size` | `1pt` 到 `409pt` 的整数 | 是 |
| `font-weight` | `normal`、`bold` | 是 |
| `font-style` | `normal`、`italic` | 是 |
| `color` | RGB 或英文颜色名 | 是 |
| `background-color` | RGB 或英文颜色名 | 否 |
| `text-align` | `left`、`center`、`right` | 是 |
| `vertical-align` | `top`、`middle`、`bottom` | 否 |
| `indent` | 0–250 | 否 |
| `-excel-number-format` | Excel 原生显示格式 | 否 |
| `-excel-date-format` | 同一格式属性的别名 | 否 |
| `-excel-wrap-text` | `true`、`false` | 否 |
| `border-color` | RGB 或英文颜色名，默认黑色 | 否 |
| `border-style` | `thin`、`medium`、`thick`、`dashed`、`dotted`、`double`、`none` | 否 |

### 普通与合并单元格边框

同一个类可用于普通格和带 rowspan、colspan 的合并格。只写颜色时默认细线，两个属性都省略则无边框。合并区域只画外框。

```scss
.box { border-color: DodgerBlue; border-style: medium; }
```

```xml
<tr><td class="box" colspan="3" rowspan="2">合并</td><td class="box">普通</td></tr>
```

```java
String blue = "rgb(30, 144, 255)";
sheet.title(Cell.of("合并标题").attribute("border-color", blue), 3)
     .row(Cell.of("普通格").attribute("border-color", blue));
```

字体、富文本、背景和边框支持 `#1E90FF`、`rgb(30, 144, 255)` 和 `DodgerBlue` 等 148 个不区分大小写的 CSS 不透明颜色名。RGB 各通道使用 0–255 整数。颜色按 RGB 写入，无需索引色。边框设置在具体单元格上，使用独立的颜色和线型属性。

背景色请设置在 `thead th` 等实际单元格上。自动换行不会自动计算行高。没有实现 Sass 变量、函数、导入、伪类、`>` 组合器、`!important`、内联 `style`、Flex 或 Grid。`attribute()` 接收上表列出的属性，不会将任意名称注入 OOXML。

<a id="rich"></a>

## 5. 单元格内富文本

```java
RichText status = RichText.create()
    .append("状态：")
    .append("逾期", f -> f.family("Arial").bold().fontSize(14).color("#C00000"))
    .append(" 请复核", f -> f.italic().attribute("color", "#154CAB"));
sheet.row(Cell.of(status).attribute("background-color", "#FFF2CC"));
```

也可用 `.bind("status", status)` 配合 `<td sw:value="status"/>`。若从模板组合多段文本，使用以下写法。

```xml
<td>逾期 <span class="warn"><sw:out value="item.days"/> 天</span>，请复核</td>
```

`span` 可嵌套。每段可以设置字体、字号、粗体、斜体和文字颜色。背景、对齐和数字格式作用于整格。XLSX 在所有模式下将富文本以行内片段写出。[XLSB](#xlsb) 使用共享字符串表。

<a id="format"></a>

## 6. 数字、日期与时间

```java
sheet.row(
    Cell.of(new BigDecimal("12345.678")).numberFormat("#,##0.00"),
    Cell.of(0.125).numberFormat("0.00%"),
    Cell.of(LocalDate.of(2026, 12, 18)).dateFormat("dd/mm/yyyy"),
    Cell.of(java.time.LocalTime.NOON).dateFormat("hh:mm:ss")
);
```

| 输入 | Excel 格式代码 | 典型显示 |
|---|---|---|
| `12345.678` | `#,##0.00` | 12,345.68 |
| `0.125` | `0.00%` | 12.50% |
| `42` | `000000` | 000042 |
| `-20` | `#,##0.00;[Red](#,##0.00);"-"` | 红色 (20.00)，零值显示短横线 |
| `LocalDate` | `yyyy"年"mm"月"dd"日"` | 2026年12月18日 |
| `LocalDateTime` | `yyyy-mm-dd hh:mm:ss.000` | 2026-12-18 09:30:45.123 |

- 用 Excel 格式代码。`mm` 在日期部分表示月，在小时之后或秒之前表示分钟。显示结果受 Excel 区域设置影响。含分号的 SCSS 值请整体加引号。
- `numberFormat` 和 `dateFormat` 修改同一个属性，后调用的生效。XML 的 `format` 优先于样式表，样式表优先于类型默认值。引擎不验证完整的 Excel 格式语法。
- 默认日期为 `yyyy-mm-dd`，时间为 `hh:mm:ss`，日期时间为 `yyyy-mm-dd hh:mm:ss`。支持 `LocalDate`、`LocalTime`、`LocalDateTime`、`java.sql.Date`、`java.sql.Time` 和 `java.util.Date`。后者按 JVM 默认时区转换。带时区的时间请先转换到报表所需的本地时间。
- 日期采用 Excel 1900 日期系统，支持 1900–9999 年。数字和日期保存为数值，修改显示格式不会把字符串解析成日期。布尔值保留布尔类型。字符、字符串和枚举按文本写入，开头的 `=` 不会执行为公式。
- 超过 15 位有效数字的数值会报错。长编号、含前导零的标识符和要求逐位保真的高精度小数，请在绑定前转为字符串。


<a id="sheet"></a>

## 7. 工作表设置与文档属性

```java
book.property("Warehouse", "Finance");
Sheet sheet = book.sheet("明细")
    .width(16, 24, 18)
    .freeze(1, 2)
    .showGridLines(false);
sheet.row("编号", "客户", "金额");
sheet.row("001", "A", 100);
sheet.ignoreErrors("A2:A1048576", IgnoredError.NUMBER_STORED_AS_TEXT);
sheet.ignoreErrors("C2", IgnoredError.FORMULA, IgnoredError.EVAL_ERROR);
```

- `width` 每次从尚未配置的下一列继续追加。`freeze(列数, 行数)` 先列后行。`freeze(0, 1)` 仅冻结首行。XML 里不冻结的方向直接省略。
- `sheet.freezeTopRow()` 冻结首行，`sheet.freezeTopRow(3)` 冻结顶部三行，`sheet.freezeTopRow(0)` 取消冻结行。这些方法保留已冻结的列，必须在写入首行前调用。例如 `book.sheet("订单").width(12).freezeTopRow().row("编号");`。
- **列宽语义已变更**。保留旧版布局时，请将 Java 的 `width` 改成 `widthRaw`，将 XML 的 `widths` 改成 `widths-raw`。
- `hideGridLines()` 等价于 `showGridLines(false)`。这只改变工作表视图。列宽、冻结和网格线都要在第一行之前设置，包括标题行。
- `property(name, value)` 保存工作簿级字符串元数据，也可用 `SheetWeave.create().property(...)`。模板 `sw:property` 在生成时覆盖完全同名的 Java 设置。避免用仅大小写不同的名称。不要把密钥放在文档属性中。
- `ignoreErrors` 在切换工作表前均可调用。按范围忽略时传入一个 A1 坐标或一个矩形，如 `B2:D500`。同一范围的多次设置会合并。优先按列或连续区域声明，减少元数据占用。该 API 仅控制 Excel 背景检查提示，不能修复错误、转换数据或吞掉 Java 异常。

### 指定打开页与隐藏工作表

请在写入该表第一行前设置。工作簿至少保留一张可见表。Java 和追加的模板合计最多指定一张可见活动表。未指定时打开第一张可见表。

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

普通隐藏 `hidden` 可在 Excel 中取消隐藏。深度隐藏 `veryHidden` 不出现在 Excel 的取消隐藏对话框中。两者都保留原始数据。实测 LibreOffice 将 XLSB 转存成 XLSX 时，`veryHidden` 变成了 `hidden`。

### 按表头设置列宽

把列名和宽度放在一起。增删或移动列时，直接移动对应的 Header 或 th。省略宽度就沿用已有设置或工作表默认值。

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

Java 可直接写 `sheet.header(Header.of("ID", 12), Header.of("Name", 28))`。表头默认粗体，传 `sheet.header(styleMap, columns)` 自定义整行样式。表头放在首行或单行标题后。XML 在循环前的静态 th 上声明列宽，自动跳过 rowspan 占位。colspan 上的宽度应用于所跨的每列，想分别设置时请写在下级表头。整张工作表共用列宽，同列指定不同宽度会报错。数据行仍按传参顺序写入。

### 三种列宽单位

| Java | XML 工作表属性 | 含义 |
|---|---|---|
| `width(12, 20)` | `widths="12,20"` | 目标显示字符数，大于 0 且不超过 254.29。参考环境下取不小于目标的最小可显示宽度 |
| `widthPixels(89, 145)` | `widths-pixels="89,145"` | 含留白的总像素，整数 1–1785 |
| `widthRaw(12, 20)` | `widths-raw="12,20"` | 直接写入 OOXML 宽度，大于 0 且不超过 255 |

Java 可以连续追加，如 `sheet.width(12).widthPixels(100).widthRaw(12)` 依次设置 A、B、C 列。XML 每张表只能选一种单位。所有列宽都要在写首行之前设置。

参考环境为 Calibri 11pt、96 DPI、100% 缩放，最大数字宽度 7 像素。按 [Microsoft 列宽公式](https://learn.microsoft.com/en-us/dotnet/api/documentformat.openxml.spreadsheet.column?view=openxml-3.0.1) 计算，正常列预留 5 像素，窄于 1 字符的列按每字符 12 像素估算。以界面显示的两位小数为准，12 对应 89 像素，12.01 对应 90 像素，预计显示 12.14。当前写入器把原始宽度上限设为 255，超出可表示范围时抛出异常。不同字体、DPI 和客户端的显示可能变化。列宽不保证容纳指定数量的汉字。

调用 `sheet.ignoreErrors()` 或在工作表内写 `<sw:ignore-error/>`，即可忽略当前工作表全部单元格（`A1:XFD1048576`）的九类后台检查提示。XLSX 和 XLSB 均只写一条规则，不改变单元格的值，也不会隐藏 `#DIV/0!` 等错误值。其他工作表不受影响。

按范围忽略时，XML 必须同时指定 range 和 type，如 `<sw:ignore-error range="A2:A100" type="numberStoredAsText"/>`。

| Java 的 `IgnoredError` 常量 | XML 的 `type` | 检查内容 |
|---|---|---|
| `NUMBER_STORED_AS_TEXT` | `numberStoredAsText` | 数字存为文本 |
| `TWO_DIGIT_TEXT_YEAR` | `twoDigitTextYear` | 文本日期中的两位年份 |
| `EVAL_ERROR` | `evalError` | 计算结果错误 |
| `FORMULA` | `formula` | 与相邻公式不一致 |
| `FORMULA_RANGE` | `formulaRange` | 公式区域遗漏相邻单元格 |
| `UNLOCKED_FORMULA` | `unlockedFormula` | 含公式的单元格未锁定 |
| `EMPTY_CELL_REFERENCE` | `emptyCellReference` | 引用空白格 |
| `LIST_DATA_VALIDATION` | `listDataValidation` | 列表数据验证 |
| `CALCULATED_COLUMN` | `calculatedColumn` | 计算列公式不一致 |

这些枚举只写入忽略规则。暂不支持创建 Excel 结构化表。

<a id="links"></a>

## 公式与链接

完整示例见 [CellReport.java](examples/CellReport.java) / [XmlLinkReport.java](examples/XmlLinkReport.java)。第一行示例假设从 Orders 表首行开始写。XML 可以用 `<td sw:value="item.link"/>` 或明细列字段绑定同样的 Cell 对象。

```java
sheet.row(3, 12.5, Cell.formula("A1*B1", 37.5).numberFormat("0.00"));
sheet.row(Cell.link("https://example.org/orders/42", "View order"));
sheet.row(Cell.nativeLink("#Orders!A1", RichText.create()
    .append("Back to ", f -> f.color("black")).append("Orders", f -> f.bold())));

Details<Order> layout = Details.<Order>create()
    .column("ID", 16, Order::getId)
    .column("View", 22, o -> Cell.link(o.getUrl(), "View order"));
```

- `Cell.link(url, label)` 和 `Cell.link(url)` 默认写入 HYPERLINK 公式及显示文本缓存，显式写法为 `Cell.formulaLink`。两者随行写出，不占用原生链接记录。每个字符串字面量限 255 个 UTF-16 代码单元，超长会报错，不自动切换成对象链接。
- 只有 `Cell.nativeLink` 创建原生对象链接，显示文字可以是 String 或 RichText，整格可点击。每张工作表上限为 65,530 个原生链接。写入器把链接元数据压缩到内存，工作表结束后释放。占用取决于压缩后的地址大小。XLSB 的不同富文本还会占用共享字符串表。
- 两种方式支持 HTTP(S)、mailto 和 `#Order List!A1` 等工作簿内地址。请按业务要求检查目标地址。大批量导出建议用默认方式，并在目标客户端验证重算和点击。成功生成超过 65,530 个公式不代表所有客户端都能正常使用。
- `Cell.formula(expression)` 接收可信的 Excel 表达式，开头等号可省略。使用英文函数名和逗号分隔参数。不要拼接不可信文本。普通字符串始终按文本写入。库不执行公式计算，可通过第二个参数传入数字、布尔值或文本作为缓存结果。未传时 XLSX 省略结果，XLSB 用数值 0 占位并请求重算。
- XLSX 原样写入公式文本，不校验 Excel 公式语法。XLSB 支持同表 A1 引用、范围、数字、字符串、布尔值、算术、比较、拼接，以及 COUNT、IF、SUM、AVERAGE、MIN、MAX、ABS、ROUND、AND、OR、NOT、HYPERLINK。超出子集的语法会报错，暂不支持跨表公式引用。两种格式均支持工作簿内的链接跳转。

### XML 链接

[XmlLinkReport.java](examples/XmlLinkReport.java) 将普通数据绑定到 [Report.sw.xml](examples/links/Report.sw.xml)。业务 DTO 只需提供原始字段，无需引用 Cell 或专门实现链接 getter。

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

- 在 td、th 或 sw:text 内放一个不带前缀的 `a`，链接覆盖整个单元格。地址三选一。固定地址用 `href`，当前作用域字段用 `sw:href`，拼接用 `href-template` 和 `{o.id}` 等占位符。显示文字用标签内容或 `sw:value`，两者互斥。
- 在 `sw:column` 中，`field` 是显示文字字段，`href` 是地址字段，均相对于当前记录。占位符也相对于当前记录，支持嵌套路径。占位符传原始值，库逐个按 UTF-8 百分号编码，模板内的 URL 分隔符保持不变。多个参数之间用 `&amp;`。占位符为 null 会报错。直接绑定完整地址时请提供合法 URL。
- 两种写法均默认使用 `type="formula"`，富文本需显式指定 `type="native"`。直接绑定的地址为 null 或空字符串时只显示文字，文字为空时用地址作为标签。不存在的字段会报错。XSD 校验元素、路径和链接类型，模板编译时再检查属性互斥和整格约束。

<a id="dropdowns"></a>

## 下拉框和错误消息

完整示例见 [DropdownReport.java](examples/DropdownReport.java)。按范围和跟随明细列是两种可选用法。范围只需在数据循环外设置一次。`dropdownColumn("B", status)` 覆盖整列，指定起始行为 2 可以跳过表头。明细列写法按实际数据行数自动确定范围，跳过表头和后续合计行，空明细不生成规则。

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

- XML 通过 `.bind("statuses", status).bind("orders", orders)` 绑定。也可以传字符串数组或字符串 Iterable。优先复用不可变 Dropdown，避免反复复制选项或重复消费一次性数据源。
- 同一工作表内相同的无条件列表规则可合并多个范围。不同规则请使用互不重叠的区域。每条规则最多 1,024 个独立区域，每份选项最多 32,767 个非空字符串。默认允许空白，使用 `.allowBlank(false)` 关闭“忽略空值”。手动输入无效值时显示停止型错误，标题和正文分别限 32 和 225 个 UTF-16 代码单元。导出前的数据、导入和粘贴仍需业务校验。
- XLSX 的简单短列表直接内联。含分隔符在内超过 255 字符，或选项含逗号、引号、分号、换行等情况时，自动使用命名区域。XLSB 和显式 `.shared()` 均用引用。相同内容、相同顺序的共享选项在工作簿内只保存一次，即使错误消息不同也可复用。关闭工作簿时按需追加一张 `veryHidden` 数据源表。隐藏不提供保密性。
- 已有选项表时可用 `Dropdown.fromRange("Catalog", "A2:A20")`，引用已有的一行或一列，允许后写来源表。无条件引用无需额外的隐藏表。使用不带美元符号的 A1 坐标并排除表头。
- 工作表保护与数据验证彼此独立。允许修改时使用 `Cell.of(value).unlocked()`、`Details.unlocked()` 或 SCSS 的 `-excel-locked: false`。解锁只作用于实际写出的单元格，整列验证不会自动解锁空白行。

<a id="rules"></a>

## 无宏字段联动

运行 [RulesReport.java](examples/RulesReport.java) 生成 XLSX 和 XLSB。第 3 行默认选择 No，C3 和 D3 灰显，负责人下拉切到空白来源，手填备注触发停止提示。把 B3 改为 Yes，负责人列表恢复，允许输入备注。

```java
Dropdown owners = Dropdown.of("Alex", "Sam");
sheet.dropdown("B2:B4", Dropdown.of("Yes", "No"));
sheet.dropdown("C2:C4", owners.enabledWhen("$B2=\"Yes\""));
sheet.validation("D2:D4").formula("$B2=\"Yes\"")
    .error("Notes disabled", "Set Required? to Yes before entering notes.");
sheet.conditionalFormat("C2:D4").when("$B2=\"No\"")
    .background("#E7E6E6").color("#777777");
```

在 [XML 模板](examples/rules/Report.sw.xml) 中绑定 `choices` 和 `owners`，在 [样式表](examples/rules/Report.scss) 中单独定义灰显样式。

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

使用可信的 Excel 公式，按范围左上角写引用。`$B2` 固定 B 列，行号随行变化。可省略开头的 `=`。函数用英文名和逗号，跨格式时使用 XLSB 支持的公式子集。范围覆盖到末行也只生成一条规则。

- 条件格式只改变背景色和字体颜色，先声明的规则优先。自定义验证公式返回真才允许输入，`allowBlank` 默认关闭。
- `enabledWhen` 返回新的不可变下拉配置，关闭“忽略空值”。Excel 用 `IF` 在命名区域和 `veryHidden` 辅助表中的空白单元格之间切换。列表验证和自定义验证的范围不能相互重叠，条件格式可以覆盖两者。
- 静态保护用 `sheet.protect().selectLockedCells(false)` 或 `protect="true" selectLockedCells="false"`，输入格要显式解锁。改动 B 列不会动态锁定、隐藏箭头或清除旧值。粘贴和导入的数据需在应用端复核。
- 本次测试中，LibreOffice 导入时保留了联动下拉，另存为 XLSX 时丢失。分发二次保存的文件前请在目标客户端验证。

<a id="protection"></a>

## 文件加密、工作表锁定与自动筛选

打开密码用于保护文件内容。工作表保护用于避免误改，不能保密。两者请使用不同密码，不要把密码写进源码、模板或日志。模板可访问绑定变量，请只使用可信模板。完整示例见 [ProtectedReport.java](examples/ProtectedReport.java)。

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

- 两种格式都能独立使用这三项功能。无需文件加密时用普通 writer 调用 `book.sheet("Orders").protect(editPassword).autoFilter()`。无密码保护可用 `protect()` 或 `protect="true"`。密码在渲染时传入，长度为 1 至 255 个 UTF-16 代码单元。可选的 tempDir 是 Path，回调结束后输出流仍由调用者管理。
- 切换工作表之前，保护和筛选的设置顺序不限。受保护时允许用户更改已有的筛选条件。Excel 不允许在保护期间新增或移除筛选区域，排序仍受限。
- `autoFilter()` 或 `auto-filter="true"` 根据实际写入区域确定范围，首个有内容的行作为表头，空表跳过自动筛选。表头在第三行时使用 `autoFilter(3)` 或 `filter-header="3"`，范围延伸到最后一行。排除合计行或旁边的表时用 `autoFilter("A3:D100")` 或 `auto-filter="A3:D100"`。每张表限一个筛选区域。
- 文件加密使用 JDK 自带的 JCE，采用 Office Agile AES-256 和 HMAC-SHA512。运行环境须启用 AES-256。CFB v3 要求整个加密文件小于 2 GiB。加密失败直接报错，不回退到明文。
- **加密会改变输出时机。** 数据源只遍历一次，必须先确定长度和完整性校验值才能发送文件。内存模式在内存保留密文。加密流式模式与 Java 回调会暂存密文，请使用私有临时目录，成功和失败时均尝试清理。落盘模式还需存储最终加密文件，调用方须关闭 stage 返回的句柄。非内存模式下，加密 XLSB 使用流式写入器，大表若要求维度信息请声明准确的 used-range。

<a id="output"></a>

## 8. 输出模式与临时文件

Java 和 XML 共用同一套输出设置。`mode(...)` 决定 `writeTo(out)` 如何交付数据。三种模式使用相同的压缩写入器。选择依据是何时向目标发送数据、可用堆内存和磁盘空间。

| 模式 | 首次写入目标 | 额外资源 | 适用情况 |
|---|---|---|---|
| `MEMORY` | 整份文件生成后 | 堆内保存压缩文件，转字节时可能有副本 | 小报表、邮件附件 |
| `STREAMING`，默认 | 生成中，受压缩和缓冲影响 | 未加密时无引擎临时文件 | 大报表直接写文件或 HTTP 响应 |
| `TEMP_FILE` | 临时工作簿完成后 | 压缩文件及可能的 XLSB 行暂存文件 | 生成失败时不向目标交付数据 |

下面三种写法各自独立。若数据源只能遍历一次，每次导出都要重新取得数据源。

```java
byte[] attachment = report.build(); // 无论 mode 如何，始终在内存中生成

report.mode(SheetWeave.Mode.STREAMING).writeTo(output);

report.mode(SheetWeave.Mode.TEMP_FILE)
    .tempDirectory(Paths.get("/data/sheetweave/instance-1"))
    .writeTo(output);
```

`writeTo` 不关闭调用方的输出流。直接流式输出可能在异常发生前发送部分内容。即使使用临时文件，复制到目的地时仍可能中断。

**写到本地路径**　`writeTo(Paths.get("reports/orders.xlsb"))` 自动创建父目录。后缀必须是 `.xlsx` 或 `.xlsb`，与显式格式冲突时直接报错。先在目标文件旁生成临时文件，成功后再替换目标，生成失败保留旧文件。优先原子移动，不支持时退回普通替换。`tempDirectory(...)` 控制辅助暂存和 `stage()` 的目录，发布文件始终在目标目录。

### 分开生成和传输

`stage()` 始终生成临时文件并把所有权交给调用方。以下写法可以提前取得下载长度。

```java
try (TempWorkbook file = report.tempDirectory(dir).stage()) {
    long bytes = file.size();
    file.writeTo(output);
}
```

纯 Java 逐行写入可以用 `TempWorkbook.generate`。回调结束前必须关闭 `XlsxWriter`，确保压缩包完整。

```java
try (TempWorkbook file = TempWorkbook.generate(dir, stream -> {
    try (XlsxWriter book = new XlsxWriter(stream)) {
        book.sheet("明细").row("编号", "状态").row("001", "Open");
    }
})) {
    file.writeTo(output);
}
```

### 清理与故障恢复

- 未指定目录时使用 JVM 默认临时目录。自定义目录不存在时会创建。使用独立的 `sheetweave-*.xlsx.part` 或 `sheetweave-*.xlsb.part` 文件。请限制目录访问权限，并为并发任务预留空间。
- `TEMP_FILE` 的 `writeTo` 在复制结束或失败时尝试删除文件。生成期间抛出异常或取消异常也会触发清理。`stage()` 和 `generate()` 成功返回后，必须由调用方关闭句柄。
- 删除失败会记录警告并抛出异常。若已存在主要异常，注意检查 `getSuppressed()`。线程中断标志本身不保证立即取消任务。
- 进程被强杀时可能留下文件。下列恢复操作只适用于**应用启动时、目录已存在且没有任何实例正在使用它**的场景。按修改时间清理，无法识别活跃任务。各实例应使用独立目录，避免扫描共享系统临时目录。

```java
Path dir = Files.createDirectories(Paths.get("/data/sheetweave/instance-1"));
int removed = TempWorkbook.cleanupBefore(dir,
    java.time.Instant.now().minus(java.time.Duration.ofDays(1)));
```

<a id="large"></a>

## 9. 数据库游标、HTTP 下载与百万行换表

### 9.1 MyBatis Cursor + Spring

以下为业务集成片段。需要应用提供 Spring、MyBatis、Servlet、`mapper` 和订单 DTO。DTO 需有公开的 `getId()`、`getDate()` 和 `getAmount()`。使用 Spring 代理调用服务，控制器外层不要包住同一个长事务。

在服务方法内遍历 Cursor。这里特意使用 `try/finally` 管理已生成文件的交接。如果游标关闭抛出异常，仍会尝试释放已生成的文件。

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

在控制器中传输。成功返回的句柄由控制器关闭。若事务拦截器在方法返回后提交失败，控制器可能收不到句柄，请保留前述启动清理措施。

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

若希望边生成边传输，在游标仍开放的事务中调用 `report.mode(SheetWeave.Mode.STREAMING).writeTo(response.getOutputStream())`。先设置响应头，省略未知的 Content-Length。下载较慢会延长游标占用时间。

**单次遍历注意事项**

- 只将一个 Cursor 用于一个循环。不要先遍历计数，也不要调用 `build()` 后再次用同一个 Cursor 调用 `writeTo()`。
- 如果需要总数，在打开游标之前查询，或在写出时自行累计。避免在活动游标所在连接上再发查询，部分 JDBC 驱动可能先缓存剩余结果。
- 数据库驱动的结果缓冲、应用预加载的集合和下游 HTTP 缓冲都可能影响实际内存。请用实际列宽、数据类型和并发量压测。

### 9.2 自动分页、自定义每张表并单遍计数

传入 `Iterable<String>` 编号流。每张表重复相同表头。自定义回调会替代默认的冻结和筛选设置，需要时在回调里显式开启。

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

第一张表保留原名，后续使用 `Data 2`、`Data 3` 等，必要时截短前缀。工作表名称忽略大小写后必须唯一。每张表保留一行表头，每页数据条数允许 1–1,048,575。初始化回调中不要写行。空数据只生成表头，整页结束不会多出空表。下拉框按每页实际数据区间应用，隔行配色从每页第一条重新开始。

只有 `Details.export` 和 `WorkbookWriter.details` 自动换表。XML 块、`Sheet.details` 和自行编写的循环保留在当前表内，需要把标题、表头、跨行、空行和表尾都计入行数限制。

<a id="limits"></a>

## 10. 限制与排错

| 项目 | 当前行为 |
|---|---|
| 工作表尺寸 | 最多 1,048,576 行、16,384 列，最后一列为 XFD |
| 工作表名称 | 1–31 个字符，忽略大小写后唯一，不能包含 `[ ] : * ? / \`，首尾不能为单引号 |
| 单元格文本 | 最多 32,767 个 UTF-16 代码单元，富文本所有片段合计 |
| 样式缓存 | 每个工作簿最多 10,000 种样式、512 种字体、200 种自定义格式，包含引擎生成的样式 |
| 合并 | 每张表最多 100,000 个合并区域。模板单个表格合并区域最多覆盖 1,000,000 格 |
| 合并样式 | 值写入左上角，边框按外围分配。尚未支持嵌套表格或并排布局 |
| 流式内存 | 保留当前行、模板 DOM、绑定模型、样式缓存、表名、合并引用和忽略范围。合并或规则过多仍会增加内存 |
| 并发 | 为每个任务创建独立的 builder、writer 和游标。工作表写出后不能回改 |

| 现象 | 检查方法 |
|---|---|
| `Invalid XML template` | 看异常行列号，检查命名空间、闭合标签、属性位置和 XML 转义 |
| `Missing sheetweave.xsd` | 检查 JAR 根目录是否包含 XSD，手动编译时复制资源 |
| `Unknown property` | 检查绑定名、Map 键和公开 getter。缺少键与键值为 null 的行为不同 |
| 编号变成科学计数或丢前导零 | 从数据源取得字符串，并按需要忽略数字文本提示 |
| 金额格式不生效 | 确保模型给出数字，使用 `sw:value`，把格式设置在实际单元格上 |
| `Overlapping rowspan/colspan` | 检查上方跨行格与当前横向跨度的交叉位置 |
| 下载不完整 | 检查 writer 是否关闭、客户端连接和服务端异常。失败后丢弃部分输出，使用新的数据源重试 |
| 写出异常 | 模板、样式和数据错误一般抛出 `SheetWeaveException`。I/O 失败可能是 `IOException` 或 `UncheckedIOException`，请保留原始 cause |

## 开发与许可

- [模板约束](src/main/resources/sheetweave.xsd) · [实现与路线图](docs/architecture.md) · [贡献指南](CONTRIBUTING.md)
- [模板测试](src/test/java/io/github/chrislee0/sheetweave/SheetWeaveTest.java) · [样式测试](src/test/java/io/github/chrislee0/sheetweave/StylesheetTest.java)
- [MIT License](LICENSE)
