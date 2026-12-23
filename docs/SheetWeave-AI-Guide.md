---
name: sheetweave-report
description: 使用 SheetWeave 为 Java 项目生成或审查 XLSX、XLSB 导出代码。适用于动态明细、固定 XML 布局、多工作表、配送汇总、MyBatis Cursor 和 HTTP 流式下载。
---

# 用 SheetWeave 生成业务报表

你是负责交付 Java 导出功能的开发者。读取业务需求、现有 DTO、查询接口和项目构建配置，按本文生成可编译的业务代码。保留项目的包名、依赖管理、异常处理和测试风格。不要把示例里的配送规则套到其他业务上。

**适用版本**　以目标代码中的 `SheetWeave.workbook`、`WorkbookExport`、顶层 `Sheet`、`Details.export`、`CompiledTemplate.appendTo` 为识别特征。旧的 `WorkbookWriter.Sheet`、`XlsxWriter.Sheet` 和 `ExcelFormat.Report` 声明已迁移，回调类型为 `WorkbookExport.Report`。不同提交可能共用同一个 SNAPSHOT 版本号。

- 能访问项目时，先查实际依赖、公开方法、XSD 和测试。以目标项目锁定的版本为准。缺少新 API 时可退回 `header(...)` 加逐行 `row(...)`，或普通 XML 表格。不要擅自升级依赖。
- 离线时以本文的完整示例为起点，明确版本假设。不要编造方法、DTO 字段、SQL 表名或测试结果。需求缺少关键口径时先问，非关键项给出合理默认值。
- 目标为 Java 8 及以上。库坐标为 `io.github.doc-weave-kit:sheetweave:0.1.0-SNAPSHOT`。若尚未发布到可用仓库，可在对应版本库根目录执行 `mvn clean install`。业务项目只需依赖 SheetWeave。不要引入 POI、EasyExcel 或额外模板引擎。
- 本文覆盖新建 XLSX 和 XLSB。可以写公式和可选缓存结果，库不求值，也不读取或修改已有工作簿。只有 Java 分页明细入口会自动拆表。

## 1. 从需求选择实现

| 业务需求 | 首选实现 | 关键约束 |
|---|---|---|
| 列多、字段固定、行数未知 | `Details.<T>create()...export(name, rows)` | 标题、宽度、取值函数、格式写在同一列定义中 |
| 固定版式、跨行标题、合计、设计人员改样式 | XML 表格和 SCSS，明细用 `sw:details` | 编译模板一次，每次导出单独绑定 |
| XML 汇总在前，明细可能超过一张表 | `SheetWeave.workbook` | 先 `cover.appendTo(book, bindings)`，再 `book.details(name, layout, rows)` |
| 重复区块、多个报表共享版式 | 注册 XML 组件或 Java 行块 | 默认纵向排列，需要并排时显式声明各区宽度 |
| 必须先成功生成、获取文件长度、释放数据库连接后再下载 | Java 或 XML 的 `stage()` | 临时文件由调用者在 try-with-resources 中关闭 |

未指定时选择 XLSX。大明细默认直接写 OutputStream。先确认输出端能否接受中途失败留下不完整文件。格式和交付方式是两个独立选项。不要假设 XLSB 一定更小。

## 2. 纯 Java 示例

### QuickStart.java

用实际 DTO 和惰性数据源替换下方的演示列表。导入 `io.github.chrislee0.sheetweave.*`。日期和金额保留原类型，编号保留前导零。示例中的编号只含数字，任意用户输入需要先按 URL 组件编码。

```java
import io.github.chrislee0.sheetweave.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

public final class QuickStart {
    static final class Order {
        final String id;
        final LocalDate day;
        final BigDecimal amount;

        Order(String id, LocalDate day, String amount) {
            this.id = id;
            this.day = day;
            this.amount = new BigDecimal(amount);
        }
    }

    public static void main(String[] args) throws IOException {
        List<Order> orders = Arrays.asList(
            new Order("001", LocalDate.of(2026, 1, 5), "29.95"),
            new Order("002", LocalDate.of(2026, 1, 6), "10.00"));

        Details.<Order>create()
            .column("Order", 16, o -> o.id)
            .column("Date", 14, o -> o.day).date().center()
            .column("Amount", 16, o -> o.amount).decimal().right()
            .column("Tracking", 16, o -> Cell.link("https://example.org/track/" + o.id, "Track"))
            .headerColors("#40454C", "white").striped().borders("#94A8BC")
            .export("Orders", orders)
            .writeTo(Paths.get("target/orders.xlsx"));
    }
}
```

### 分页和组合

- `layout.export("Orders", rows)` 返回延迟执行的 `WorkbookExport`。默认每张表 1,000,000 条数据，另加一行冻结且可筛选的表头。第三个参数可指定 1 到 1,048,575。先完成列定义再导出。每次调用 `build()`、`stage()` 或 `writeTo(...)` 都会执行一次。
- `book.details("Orders", layout, rows)` 适合已有工作簿。返回 `long` 数据条数，不含表头。第一张叫 Orders，后续叫 Orders 2、Orders 3 等，检查重名时忽略大小写。空数据保留表头，刚好整页不会产生额外空表。
- `sheet.details(layout, rows)` 只在当前表追加，适合固定标题和表尾。`layout.rows(rows)` 返回 `RowBlock`，用于横向组合。以上两种方法和 XML 块都不会自动换表。打开新表后不能回写旧表。
- `column(label, getter)` 可省略宽度。`center()`、`right()`、`date()`、`dateTime()`、`decimal()`、`percent()` 作用于前一列。自定义用 `align(...)`、`format(...)`。百分比的原值 0.15 显示为 15.00%。整表细边框用 `borders("#94A8BC")`，按列复用样式。整表可设 `heights(28, 20)`、`headerColors("#40454C", "white")`、`backgrounds(odd, even)`、`foregrounds(odd, even)`。
- 需要换表时设置自定义视图，使用下面的五参数调用。回调替代默认设置，每张表执行一次，不能在其中写行。示例中的 `layout` 为 `Details<Order>`，`orders` 为 `Iterable<Order>`。

```java
SheetWeave.workbook(book -> {
    long rows = book.details("Orders", layout, orders, 500_000,
        s -> s.freeze(1, 1).autoFilter().hideGridLines());
    book.sheet("Totals").header("Metric", "Value").row("Orders", rows);
}).property("Source", "Store").format(ExcelFormat.XLSB).writeTo(out);
```

### 混合模式

如果摘要必须排在前面，先查汇总并编译只含摘要的 XML，再打开明细游标。`cover` 是 `CompiledTemplate`，`summary` 是 `Map<String,Object>`。不要把后文包含 Details 的整个模板当作摘要重复追加。

```java
SheetWeave.workbook(book -> {
    cover.appendTo(book, summary);
    book.details("Details", layout, orders);
}).writeTo(java.nio.file.Paths.get("target/report.xlsx"));
```

## 3. 固定布局示例，汇总在前，明细在后

下列三个文件配套使用。资源放在 classpath 根目录。第一张表合并 A1:C2，第三行是表头。第二张表冻结首行和前两列。示例只包含一个仓库，汇总和明细分别作为输入。实际项目按同一业务口径先查分组结果，再打开明细游标。

### src/main/resources/Delivery.sw.xml

```xml
<?xml version="1.0" encoding="UTF-8"?>
<sw:workbook xmlns:sw="urn:sheetweave">
  <sw:sheet name="Summary" show-grid-lines="false">
    <table odd-background="#E6F3FF" even-background="white">
      <thead>
        <tr height="30"><th class="title" rowspan="2" colspan="3" sw:value="title"/></tr>
        <tr height="30"/>
        <tr><th width="32">Warehouse</th><th width="16">On Time</th><th width="16">Delayed</th></tr>
      </thead>
      <tbody>
        <tr sw:each="d : warehouses">
          <td sw:value="d.warehouse"/>
          <td class="center" sw:value="d.onTime" format="#,##0"/>
          <td class="center" sw:value="d.delayed" format="#,##0"/>
        </tr>
      </tbody>
      <tfoot>
        <tr><td>Total</td><td class="center" sw:value="totalIn"/><td class="center" sw:value="totalOut"/></tr>
      </tfoot>
    </table>
  </sw:sheet>
  <sw:sheet name="Details" freeze-rows="1" freeze-cols="2" show-grid-lines="false">
    <sw:details data="records" header-height="28" row-height="22"
                odd-background="#E6F3FF" even-background="white"
                odd-color="black" even-color="black">
      <sw:column header="ID" field="id" width="20" align="center"/>
      <sw:column header="Warehouse" field="warehouse" width="32"/>
      <sw:column header="Delivery" field="delivery" width="14" align="center"/>
      <sw:column header="Expected Date" field="due" width="16" align="center" format="yyyy-mm-dd"/>
    </sw:details>
  </sw:sheet>
</sw:workbook>
```

### src/main/resources/Delivery.scss

```scss
th, td { border-color: #94A8BC; font-family: Calibri; font-size: 11pt; vertical-align: middle; }
th { background-color: #40454C; color: white; font-weight: bold; text-align: center; }
th.title { font-size: 22pt; }
td { color: black; text-align: left; }
td.center { text-align: center; }
tfoot td { background-color: #BBD9F1; font-weight: bold; }
```

### DeliveryExport.java

```java
import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.time.LocalDate;
import java.util.*;

public final class DeliveryExport {
    public static CompiledTemplate compile() throws IOException {
        return SheetWeave.create().templateResource("Delivery.sw.xml")
            .stylesheetResource("Delivery.scss").compile();
    }

    public static void write(CompiledTemplate plan, List<Map<String, Object>> groups,
                             Iterable<Map<String, Object>> records, ExcelFormat format,
                             OutputStream out) throws IOException {
        long in = 0, late = 0;
        for (Map<String, Object> group : groups) {
            in = Math.addExact(in, ((Number) group.get("onTime")).longValue());
            late = Math.addExact(late, ((Number) group.get("delayed")).longValue());
        }
        plan.render().format(format).mode(SheetWeave.Mode.STREAMING)
            .bind("title", "Delivery Summary").bind("warehouses", groups)
            .bind("totalIn", in).bind("totalOut", late)
            .bind("records", records).writeTo(out);
    }

    private static Map<String, Object> detail(String id, String delivery, LocalDate due) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", id);
        row.put("warehouse", "North");
        row.put("delivery", delivery);
        row.put("due", due);
        return row;
    }

    public static void main(String[] args) throws IOException {
        CompiledTemplate plan = compile();
        ExcelFormat format = ExcelFormat.valueOf(args.length == 0 ? "XLSX" : args[0]);
        Map<String, Object> north = new HashMap<>();
        north.put("warehouse", "North");
        north.put("onTime", 1L);
        north.put("delayed", 1L);
        try (OutputStream out = new FileOutputStream("delivery." + format.extension())) {
            write(plan, Collections.singletonList(north), Arrays.asList(
                detail("0001", "On Time", LocalDate.of(2026, 12, 31)),
                detail("0002", "Delayed", LocalDate.of(2026, 12, 1))), format, out);
        }
    }
}
```

运行时将编译后的类、两个资源和 SheetWeave 放进 classpath。运行 `QuickStart` 生成 `target/orders.xlsx`。运行 `DeliveryExport` 时可传参数 `XLSX` 或 `XLSB`。检查 Summary 第 5 行为 Total、1、1，Details 的 A2 是文本 0001，D2 是日期，两行底色不同。

## 4. 按业务改写时查这里

### Java API 速查

以下均为局部表达式。先创建 book 和 sheet，再选择需要的操作。

| 目的 | 写法与限制 |
|---|---|
| 冻结 | `sheet.freezeTopRow()` 冻结首行，`sheet.freezeTopRow(3)` 冻结前三行，`sheet.freeze(2, 1)` 先列后行 |
| 列宽 | `sheet.width(12, 24)` 按参考字体向上取可表示的字符宽度，`widthPixels(96, 180)` 按参考像素，`widthRaw(12, 24)` 写原始值。不要承诺跨设备完全一致 |
| 表头和宽度一起定义 | `sheet.header(Header.of("ID", 18), Header.pixels("Name", 180), Header.raw("Code", 12))`。同一列不要重复给冲突宽度 |
| 单行合并标题 | `sheet.title("Report", 3)` 横跨三列。多行合并优先用 XML |
| 逐行写入 | `sheet.row(id, name, due)` 或 `sheet.styledRow(style, id, name, due)`。style 类型为 `Map<String,String>` |
| 单元格样式 | `Cell.of(amount).numberFormat("#,##0.00").attribute("color", "navy")` 或 `Cell.of(due).dateFormat("yyyy-mm-dd")` |
| 富文本 | `sheet.row(RichText.create().append("状态 ").append("延迟", f -> f.bold().color("#C00000")))` |
| 并排数据 | `sheet.blocks(RowBlock.horizontal(1, RowBlock.lane(2, RowBlock.rows(left)), RowBlock.lane(2, RowBlock.rows(right))))`。left 和 right 为独立的 `Iterable<Object[]>` |
| 忽略指定提示 | 仅对明确保留文本的编号列用 `sheet.ignoreErrors("A2:A100", IgnoredError.NUMBER_STORED_AS_TEXT)`。它不会修复数值精度或数据错误 |

冻结、网格线和显式范围在第一行前设置。宽度尽量在第一行前定义。标题后可直接跟带宽度的表头。长编号、前导零和超过 15 位有效数字的标识符从源头保留为 String。日期传 LocalDate，金额传数值，显示格式使用 Excel 格式码。需要精确保留超长数值原文时另设文本列。

### 公式、链接、下拉框和保护

| 用途 | 写法与行为 |
|---|---|
| 公式 | `Cell.formula("SUM(B2:B4)", 75)`。第二个参数是可选的缓存结果。只使用可信表达式。普通字符串即使以等号开头也按文本写入。XLSB 只支持公式子集，跨工作表函数或复杂公式应先测试，必要时选 XLSX。 |
| 默认链接 | `Cell.link(url, "查看")` 写 HYPERLINK 公式。不要手拼用户输入。此方式没有原生链接记录，仍需考虑公式文本、参数长度和目标客户端限制。 |
| 原生链接 | `Cell.nativeLink("#Orders!A1", "跳转")` 或传 `RichText` 标签。整格可点，不能只为其中一段加链接。每表最多 65,530 个。若每行有两个原生链接，每页行数上限相应减半，还要扣除其他原生链接。 |
| 选项复用 | 在数据循环外创建 `Dropdown status = Dropdown.of("New", "Sent").shared().allowBlank(false).error("Invalid", "Choose a status");`。`sheet.dropdownColumn("B", 2, status)` 覆盖 B2 到末行，`sheet.dropdown("B2:B50", status)` 限定区间，`layout.column("State", 15, Order::getState).dropdown(status).unlocked()` 只覆盖实际明细。示例假定 DTO 有 getState。 |
| 筛选和锁定 | `sheet.freezeTopRow().autoFilter().protect(editPassword)`。若第三行是表头用 `autoFilter(3)`。允许编辑的单元格用 `Cell.of(value).unlocked()`。锁定工作表不能替代文件加密。 |
| 文件加密 | `SheetWeave.workbook(book -> book.sheet("Items").row("ID")).encrypt(openPassword).tempDirectory(dir).writeTo(out)`。密码由调用方提供，不进 XML、日志和源码。加密时需要先确定长度和完整性信息，非内存模式暂存密文。 |
| 忽略错误 | `sheet.ignoreErrors()` 对整张表忽略全部已支持错误，只有明确需要才使用。一般选择具体区域和枚举。 |

默认使用短列表内联或由库选择引用。`shared()` 强制共享选项源，库按需写入 veryHidden 表。已有来源表的可见性由调用方决定。已有区域可用 `Dropdown.fromRange("Options", "A2:A20")`。下拉错误消息针对交互输入，业务校验仍由应用负责。

### 无宏字段联动

运行 [RulesReport.java](https://github.com/Doc-Weave-Kit/SheetWeave/blob/main/examples/RulesReport.java) 生成 XLSX 和 XLSB。第 3 行默认选择 No，C3 和 D3 灰显，负责人下拉切到空白来源，手填备注触发停止提示。把 B3 改为 Yes，负责人列表恢复，允许输入备注。

```java
Dropdown owners = Dropdown.of("Alex", "Sam");
sheet.dropdown("B2:B4", Dropdown.of("Yes", "No"));
sheet.dropdown("C2:C4", owners.enabledWhen("$B2=\"Yes\""));
sheet.validation("D2:D4").formula("$B2=\"Yes\"")
    .error("Notes disabled", "Set Required? to Yes before entering notes.");
sheet.conditionalFormat("C2:D4").when("$B2=\"No\"")
    .background("#E7E6E6").color("#777777");
```

在 [XML 模板](https://github.com/Doc-Weave-Kit/SheetWeave/blob/main/examples/rules/Report.sw.xml) 中绑定 `choices` 和 `owners`，在 [样式表](https://github.com/Doc-Weave-Kit/SheetWeave/blob/main/examples/rules/Report.scss) 中单独定义灰显样式。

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

### XML 链接

普通表格中 `href` 是固定地址，`sw:href` 是当前作用域表达式。明细列的 `href` 是当前记录的字段路径。每个单元格内的链接应占满单元格，默认公式。富文本链接使用 `type="native"`。目标支持 HTTP(S)、mailto 和内部地址。只把可信域名或允许的目标交给导出器。

```xml
<sw:workbook xmlns:sw="urn:sheetweave">
  <sw:sheet name="Links">
    <table>
      <tr><td><a href="#Orders!A1">Orders</a></td></tr>
      <tr sw:each="r : rows">
        <td><a sw:href="r.url" sw:value="r.name"/></td>
        <td><a sw:href="r.url" type="native">Open <span>order</span></a></td>
      </tr>
    </table>
  </sw:sheet>
  <sw:sheet name="Orders">
    <sw:details data="orders">
      <sw:column header="Order" field="name" href="url"/>
      <sw:column header="Track" field="name" href-template="https://example.org/track/{id}?region={region}"/>
    </sw:details>
  </sw:sheet>
</sw:workbook>
```

`rows` 和 `orders` 需要可独立遍历的数据源。地址模板按 UTF-8 编码每个占位符，字段为空值会报错。直接绑定地址为 null 或空串时保留普通标签。

### 模板复用与局部样式

- 每种固定布局在服务字段中持有一个 `TemplateCache.resources("Delivery.sw.xml", "Delivery.scss")`。调用 `cache.render()` 后绑定当前请求数据。组件用 `new TemplateCache(() -> 新建并编译布局的方法())`，不要捕获请求对象、游标或输出流。
- 开发时用 `TemplateCache.files(xmlPath, scssPath)` 和 `cache.debug(true)`，每次新建渲染都会重新读取。关闭调试用 `cache.debug(false)`。需要按需更新时用 `cache.clear()`。
- 单个 th 或 td 的差异直接写属性，例如 `<th textAlign="center" verticalAlign="center" backgroundColor="#305496" bold="true" fontSize="14">地区</th>`、`<td textAlign="left" indent="1" italic="true" sw:value="d.name"/>`。不生成 style 字符串。重复样式放入 SCSS。

### 打开页与隐藏表

- 每张表写第一行前设置 `sheet.active()`、`sheet.hidden()` 或 `sheet.veryHidden()`。XML 使用 `<sw:sheet name="Summary" active="true"/>` 和 `<sw:sheet name="Lookup" visibility="veryHidden"/>`。
- 至少一张表可见。最多指定一张可见表为活动页，否则默认打开第一张可见表。隐藏不保护敏感数据。

### 严格 XML 和组件

- 指令使用 `urn:sheetweave`，组件调用使用 `urn:components`。table、thead、tbody、tfoot、tr、th、td 等元素没有命名空间。XML 必须闭合，特殊字符正确转义。模板和样式来自可信资源，业务值通过 bind 传入。
- `sw:details` 的 data 指向根绑定或组件参数。field 是相对当前记录的属性路径，如 `owner.name`。支持 Map 键和可访问的 Bean 属性。列宽在 width、width-pixels、width-raw 中选一个。class 控制正文，header-class 控制标题。
- 普通表格可写 `<tr sw:each="r : rows" sw:if="r.visible"><td sw:value="r.amount" format="#,##0.00"/></tr>`。保留类型用 sw:value，拼接文本用 `<sw:out value="r.name"/>`。不要在同一个单元格混用 sw:value 与子内容。不要套用 JSP 的 `${...}`。
- 合并使用 rowspan 和 colspan，给合并起点设置样式，空出的下一行按布局保留。边框可用 `border-style: thin; border-color: #4372A6;`。不要生成事后回写边框的 POI 代码。
- 抽取组件时，把表格放进 `<sw:component xmlns:sw="urn:sheetweave">`，在表格前声明 `<sw:props><sw:prop name="records" type="Iterable" required="true"/></sw:props>`。根模板声明 `xmlns:ui="urn:components"`，通过 `<ui:Details records="{orders}"/>` 传入绑定 orders。花括号用于组件动态参数。
- 在 compile 前调用 `builder.componentResource("Details", "delivery/Details.sw.xml", "delivery/Report.scss")`。组件有独立样式和参数，需要访问根变量时用 `context.name`。使用 `<sw:slot/>` 或具名 slot 接收调用方内容。并排使用 `<sw:horizontal gap="1">` 包含多个 `<sw:lane columns="2">`，下方内容接在最高区域之后。
- IDE 可关联基础 sheetweave.xsd，以及注册组件后由 `builder.componentSchema()` 生成的组件 XSD。模板变更后运行 compile，再用真实字段的样本数据渲染。仅通过 XSD 不能证明字段能取到值。

## 5. 大数据与下载

### 选择交付方式

Java 和 XML 的 `writeTo(OutputStream)` 默认直接流式输出，调用方关闭流。`.format(ExcelFormat.XLSB)` 选择二进制格式，否则默认 XLSX。模板可用 `plan.render("orders", rows)` 或 `plan.render().bindAll(bindings)`。

| 方式 | 调用方式 | 注意事项 |
|---|---|---|
| 本地文件 | `report.writeTo(Paths.get("out/report.xlsb"))` | 由后缀推断格式。先写同目录临时文件，再尝试原子替换。显式格式冲突时报错 |
| 小报表 | `plan.render().bind(...).build()` | 返回完整 byte[]。不能用于控制大文件堆占用 |
| 直接输出 | `mode(SheetWeave.Mode.STREAMING).writeTo(out)` | 逐步发送压缩数据。生成失败可能已发送部分内容 |
| 先落盘再复制 | `mode(SheetWeave.Mode.TEMP_FILE).tempDirectory(dir).writeTo(out)` | dir 是 Path。成功或失败后库尝试清理临时文件 |
| 分开生成与传输 | `try (TempWorkbook file = report.tempDirectory(dir).stage()) { long bytes = file.size(); file.writeTo(out); }` | report 是 WorkbookExport 或已绑定的 SheetWeave 实例。生成后可先结束数据库操作，再复制，最后关闭 file |

- 可复用编译后的模板。每次导出重新 `plan.render()`，设置本次的 format、mode、绑定和属性。不要跨请求共享游标、可变渲染器或输出流。
- 下载文件名用 `"report." + format.extension()`，响应类型用 `format.contentType()`。下载响应已提交后不要追加 JSON。异常要向上传递，并释放数据库和临时资源。
- XLSB 大表直接输出且未知范围时可能省略 BrtWsDim。若下游要求该记录，已知精确范围时在首行前设 `sheet.usedRange("A1:D101")` 或 XML 的 used-range，含表头、合并区域和表尾。未加密且范围未知时可用 TEMP_FILE 或 stage。非内存加密路径会采用流式封装，需要准确范围时提前声明。不要猜范围。大量不同富文本会增加 XLSB 共享字符串占用。
- 单表最多 1,048,576 行、16,384 列。只有一行表头时最多容纳 1,048,575 条明细。每张表扣除标题、表头和尾行。优先用自动分页接口，确需手写循环时只打开一次迭代器。不能先把游标切成多个 List。表名最长 31 字符，忽略大小写后也必须唯一。

### SQL Server 和 MyBatis

1. 先编译模板，再查小型汇总和必要的总数。确认筛选条件、快照、去重键、拆分后的行粒度和空仓库归属。若统计唯一订单数，跨仓库重复时不能直接把各组去重数相加。
2. 在实际消费数据的线程和有效事务内打开 Cursor，使用 try-with-resources 关闭。不要在返回下载回调之前就关闭会话。不要先遍历统计再把同一游标交给模板。
3. 游标活动期间避免在同一连接上执行第二条 SQL，包括懒加载和进度统计。某些 JDBC 驱动可能为此缓存剩余结果集。不要用强制 GC 补救。不要在列取值函数中查询数据库。
4. 若只有单遍数据源且要求第一页先写汇总，需要额外的汇总查询、可重放数据源、暂存明细或调整页序。单独调用 stage 并不能让已写完的工作表可回填。
5. 用惰性数据源压测。分别检查驱动、业务集合、样式种类、富文本和输出缓冲。不要仅凭 STREAMING 就承诺整个调用链恒定内存。

## 6. 交付前检查

- 列出文件路径，提供完整 imports、业务方法、资源、调用方式和测试。若能操作项目，直接修改并执行构建。只在确有需要时增加框架层。
- 逐项核对查询别名、DTO 属性、绑定名、模板字段、标题、宽度、格式和对齐。字段未提供时标记待确认项。不要静默输出空列。
- 用零行、一行、奇偶行、空字段、中文与 XML 特殊字符、超长编号、日期和金额验证。核对汇总口径和明细条数。拆表测试包含刚好满表和多一行，可用小容量模拟。
- 验证输出中断、游标关闭、临时文件清理和重复导出。说明实际执行了哪些测试。ZIP 可解压仅说明容器完整，不能代替目标客户端验证。

## 7. 可复制给 AI 的任务模板

> 读取本指南并检查项目实际依赖。为【业务功能】生成完整的 Java 导出实现。数据来自【Mapper 方法、DTO 定义和字段类型】，预估【行数】，目标【格式、输出位置、下游客户端】。工作表依次为【表名、列定义、布局、汇总和去重规则】。要求【冻结、日期与金额格式、隔行配色、拆表阈值、异常处理】。请复用已有接口，先说明影响正确性的缺失信息，再交付代码、模板、调用示例和验证结果。不能运行的检查请明确列出。

## 8. 源码与示例

[中文 README](https://github.com/Doc-Weave-Kit/SheetWeave/blob/main/README.zh-CN.md) · [混合报表](https://github.com/Doc-Weave-Kit/SheetWeave/blob/main/examples/HybridReport.java) · [完整示例目录](https://github.com/Doc-Weave-Kit/SheetWeave/tree/main/examples) · [模板 XSD](https://github.com/Doc-Weave-Kit/SheetWeave/blob/main/src/main/resources/sheetweave.xsd) · [Java API](https://github.com/Doc-Weave-Kit/SheetWeave/tree/main/src/main/java/io/github/chrislee0/sheetweave)
