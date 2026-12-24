# SheetWeave API

[English](API.md) · [可运行示例](../examples/README.md)

静态导入 `io.github.chrislee0.sheetweave.SheetWeave.*`。每次任务单独创建导出对象。构建器和写入器限单线程使用，不可变的 Style 与 ColumnProfile 可以复用。

## 跨报表复用样式

在 [ReportStyles.java](../examples/ReportStyles.java) 中定义不可变常量，使用 `cell(value).style(BASE)` 或 `field("Name", String::toString).headerStyle(HEADER).style(BASE).width("35mm")`。可运行 [SharedStyleReport.java](../examples/SharedStyleReport.java) 生成两份独立的报表。

```java
public static final Style BASE = style().font("Arial").fontSize(11);
public static final Style HEADER = BASE.derive().bold().center()
    .background("#17365D").color("#FFFFFF");
```

从 `SheetWeave` 静态导入 `style`。无参 `derive()` 返回不可变起点，可省略。带参 `derive(other)` 仅覆盖对方明确指定的属性。支持 `bold()`、`italic()`、`wrap()` 及布尔重载，还有 `noWrap()`、`left()`、`center()`、`right()`。在 Details 上，`headerStyle` 应用于全部表头，`style` 应用于最后声明列的正文。多线程仅共享样式常量，分别创建导出对象。

- `font("Arial")` 引用阅读端字体。每段可单独设置字体，例如 `RichText.create().append("Name", BASE).append("姓名", BASE.font("Microsoft YaHei"))`。分段只取字体相关属性。Excel 文件不嵌入字体，也不存储按字符回退的候选列表。
- `fontSize(11)` 默认磅，也可写 `fontSize("14px")`。支持 pt、px、mm、cm、in、pc，1in = 72pt = 96px = 6pc。字号限 1 到 409 磅，XLSX 和 XLSB 均四舍五入到 1/20 磅。
- 固定列宽的数字或 `ch` 表示显示字符数，`raw` 表示 Excel 文件原始宽度。物理单位基于 Calibri 11、96 dpi 近似到最近的整像素，范围 1 到 1785 像素。支持 Field、Header.of、Details.column、SheetSpec.width/widths 和 `Sheet.width("12ch","2in")`。自动列宽的上下限仍按字符数。
- INI 可写 `Owner = 35mm, font=Arial, font-size=10.5pt, left`。Java 的显式配置逐项覆盖 INI。

## 组合和布局

| 接口 | 行为 |
|---|---|
| `workbook(sheet(...), ...)` | 按序输出工作表。用 `workbook(book -> ...)` 直接操作写入器并追加汇总。 |
| `sheet(name, blocks...)` | 可链式设置 `freeze(列数,行数)`、`filter(表头行号)`、`active()`、`visibility(...)`、`defaultHeight(磅)` 和 `configure(s -> ...)`。 |
| `row(values...)`、`cell(value).span(列数,行数)` | 合并后自动避让占用区域，边框绘制在外围。单行可用 `height(磅)`，范围 1–409。 |
| `table(...)`、`fragment(...)` | 前者有独立的合并网格，后者沿用当前网格。 |
| `each(source, x -> row(...))`、`when(show, () -> row(...))` | 逐条展开，条件为假时不执行分支。列宽必须在输出表数据前确定。 |
| `RowBlock.horizontal(gap, RowBlock.lane(width, blocks...), ...)` | 左右分栏同步推进，行高取最大值，间距和栏宽按列数计。 |
| `dataTable(source, field(...), ...)` | 支持 Iterable、Iterator 和 Stream，自动写表头，数据不自动跨表。 |
| `pagedSheet(name, rowsPerSheet, iterable, fields...)` | 单次遍历，自动换表并重建表头。页满后没有多余空表，空数据仍输出表头。 |
| `Details.create()` | 可配置隔行色、边框、下拉框和表头颜色。`export`、`book.details` 支持分页，`sheet.details` 在当前表追加。 |

`field(...).id("owner")` 设置稳定且唯一的字段标识。字段可用 `width(35)` 或 `autoWidth(100,12,45)`。自动宽度按表头和前 100 行估算，最小 12、最大 45，非拉丁文字按近似值计算，数字格式不参与估算。每表最多采样 10,000 行、250,000 个单元格，缓存已提取的值且不会重新调用 getter。采样会在布局阶段打开数据源，返回值应保持稳定。

`sheet(...).width("owner",35)` 按 ID 覆盖列宽，`widths(1,4,18)` 指定 A 到 D 列。未指定物理列宽时，多个表格共用同一列的宽度必须一致。默认宽度按 Calibri 11、96 dpi 的显示字符数向上取整，文件原始宽度不能超过 255。底层支持 `widthPixels` 和 `widthRaw`。

## 流式生成带样式的明细表

`pagedSheet` 接收 `Iterable<T>`、`Iterator<T>` 和 Java 8 的 `Stream<T>`。以下代码使用前面定义的样式及调用方提供的 OutputStream。`write(outputStream)` 默认使用 STREAMING，逐行读取数据，达到数据行上限后自动换表并重复表头。单表可用 `dataTable`。动态月份列和两种格式的完整示例见 [StreamingStyleReport.java](../examples/StreamingStyleReport.java)。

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

### 流式读取与资源归属

- 固定宽度直接消费数据，自动宽度只缓存受限样本。每份报表仅消费一次 Iterator 或 Stream。由调用方在写出完成或失败后关闭输入流、数据库游标和输出流。MyBatis Cursor 可按 Iterable 传入，写出期间保持会话和事务有效。
- `write(outputStream)` 直接写入调用方的流。网络断开、异常和取消都可能留下不完整的字节。需要成功后再发布时用 `write(path)`。千万行导出避免 `build()`、MEMORY、预先收集 List 和全量排序。驱动缓冲以及 Stream 的有状态操作仍可能占用大量内存。
- `ExportStats` 在原有计数外返回 `fonts`、`fills`、`borders` 和 `numberFormats`。前三者含内置项，最后一项只计自定义格式。行数包括表头。

### 样式作用域与覆盖顺序

- `compose(a,b)`、`a.derive(b,c)`、`cell(value).style(a,b)` 按从左到右逐属性覆盖，显式 false 生效。使用 `row(...).style(a,b)` 或 `table(...).bodyStyle(a)` 设置默认值，单元格样式最后生效。手写的表头行用 `row(...).style(HEADER)`，`headerStyle` 专门作用于自动生成的明细表头。
- `fields(a,b).width(18).style(BASE,MONEY).headerStyle(HEADER)` 提供组默认值，单列显式宽度和自动宽度优先。动态列使用 `fields(months, m -> field(m.getName(), (Order r) -> r.amount(m)))`。列定义只展开一次。可传入空组，但最终表格至少要有一列。
- `columnStyle(3,14,MONEY)` 按从 1 开始的物理列范围设置，包括两端，也适用于普通函数式数据行。`columnStyle(ids("start","end"), DATE)` 按明细字段的精确 ID 设置。未匹配的 ID 不生效。普通行自身样式优先于列范围。
- 明细正文优先级由低到高为 INI、工作簿主题、工作表与组件正文、列组、物理列范围、字段 ID、单列、隔行颜色、行级规则、字段条件规则、内联单元格。表头单独按默认粗体、工作表、组件、列组、字段和内联样式合并。
- `styleWhen(predicate, a,b)` 和 `styleBy(record -> ...)` 在生成时按声明顺序执行，后者返回 null 时保留之前的样式。采样数据不会重复调用。优先返回共享常量。需要在用户修改 Excel 后重算显示时用 `conditionalFormat`。
- Field 和 Style 均支持 `date()`、`dateTime()`、`decimal(2)`、`percent(1)`。Style 还支持 `indent(2)`、`top()`、`verticalCenter()`、`bottom()`、`borderBottom("#17365D")` 及其他三个方向。单边颜色优先于通用颜色。

明细表头含换行符时默认换行。未指定表头高度时根据字号和行数估算高度，最大 409 pt。可用 `headerStyle(style().noWrap())` 关闭。

## 主题、分页和诊断

[ThemeReport](../examples/ThemeReport.java) 使用不可变的 `theme().body(...).header(...).row(...).role("amount", ...)`。前三项分别用于明细数据、自动表头和普通函数式行。`workbook(...).theme(company)` 设置默认主题，`sheet(...).theme(local)` 逐属性覆盖，包含同名样式。列组、字段、行块、单元格都可调用 `role("amount")`，本对象显式样式优先。引用未定义的名字会报错。`company.style("amount")` 可单独取出样式。

用 `component("title", ctx -> row("第 " + ctx.page + " 页"))` 自定义组件，或用 `block.named("totals")` 标记已有组件。只读上下文提供实际表名、逻辑表名、从 1 开始的页号、路径、格式、主题、继承样式和 `measure`。用 `measure.firstColumn`、`availableColumns` 和 `fits(n)` 判断列空间。`displayWidth(text)` 估算文本宽度，`rawWidth("30mm")` 换算文件宽度。每次打开组件都会调用工厂，避免在工厂中遍历数据。

`pageHeader(...)`、`pageFooter(...)` 在每张工作表正文前后插入普通行，空数据也生效。请为这些行和列标题预留空间，重复组件的数据源须能重复读取。若有一行标题，用 `freeze(0,2).filter(2)`。自动推断的筛选区域排除页首、页尾组件。

- `debug(System.out::println)` 同步输出列位置、组件包围区域、整份工作簿未命中的 INI 配置和可确定的错误位置。命中后被覆盖的规则算已使用。布局和采样阶段可能还没有行号。事件省略单元格值，表名和字段 ID 等元数据仍可能敏感。用户 getter 抛出的原始异常会继续向外传递。
- `measure()` 开启 `ExportStats.phases`。layout 统计打开行块和采样，rows 统计初始化和逐行写入，finalizing 统计关闭工作簿。后续文件发布、传输和加密收尾不计入。每阶段提供 `elapsedNanos`、`samples` 和 `sampledPeakHeapBytes`。阶段切换、统计快照和每 1,024 行采样一次，覆盖整个 JVM，可能漏掉瞬时峰值。`styleCacheHits`、`styleCacheMisses` 统计样式叠加缓存。默认关闭统计。

## XLSX 阅读和导航

完整示例见 [OfficeReport.java](../examples/OfficeReport.java)。升级后请重新编译调用方。`dataTable`、`Details.rows` 现在返回 `DataTable<T>`，`pagedSheet` 返回 `PagedSheet<T>`。仍可赋值给 RowBlock 和 SheetSpec，已有编译产物需要重新构建。

### 整行和批量列设置

- 先设置 `striped()` 或 `striped(奇数行颜色,偶数行颜色)`、`rowStyleWhen(条件,样式...)`、`rowStyleBy(记录 -> 样式)`，再调用通用组件或工作表方法。每条规则对每条记录按声明顺序执行一次，返回 null 时沿用之前的样式。每张表从奇数行底色开始。DataTable 返回新对象，PagedSheet 和 Details 在原对象上设置。Details 自定义底色用 `backgrounds(odd,even)`。
- `columns("net","tax").width(18).style(MONEY).right().end()` 精确匹配字段 ID。`columns(3,14).format("0.00").wrap().visible()` 选择从 1 开始且含两端的物理列。还支持 `left()`、`center()`、`hidden()`、`hidden(boolean)`。可继续选列，也可用 `end()` 返回工作表。ID 样式应用于明细正文，物理列样式也覆盖普通函数式行。
- 列宽和显隐优先级从高到低为物理列范围、字段 ID、单列、列组、INI。重复设置同一物理列时后者生效。指定物理列或 ID 固定宽度后，该列的旧采样设置失效。跨页统一使用固定宽度，日期和金额请按格式化后的最长显示值预留空间。

### 阅读操作

- `freezeHeader()` 冻结到首个自动生成的明细表头，`freezeHeader(1)` 同时冻结首列。SheetSpec 的 `autoFilter()` 仅筛选首个明细表，支持动态标题、页尾和横向布局。底层对应 `Sheet.filterDetails()`。手写表头用 `freeze(列数,行数)` 和 `filter(表头行号)`。智能冻结会暂存表头之前的标题区域，上限为 1,048,576 个 XML 字符或 2 MiB 二进制记录。超长前言请显式指定冻结行数。
- `autoHeight()` 仅在写当前行时，根据固定列宽、换行符和字号估算已开启换行的纯文本行高，最高 409 磅。显式行高优先。富文本、纵向合并和精确字体度量不在估算范围内。列宽保持不变。
- `zoom(90)` 接受 10 到 400 的百分比，`focus("B4")` 选中并定位单元格，`tabColor("#167C80")` 设置标签颜色。`groupRows(4,8)`、`groupColumns(3,5,true)` 按物理行列分组，第三个参数为 true 时默认折叠。最多七层，折叠范围之后需留一行或一列用于折叠标记。隐藏和折叠都保留原始数据。
- `workbook(...).contentsSheet("目录")` 在全部可见分页写完后追加带链接的目录页。无参时名称为 Contents，必须与其他表名不同。未显式激活其他表时默认打开目录。每张可见表占一个原生链接，跳过隐藏表及校验辅助表。
- **XLSB** 支持整行样式、批量列设置、智能冻结和筛选、行高估算、缩放与目录链接。标签色、定位、分组折叠仅在 XLSX 生效。

### 导出成本控制

`compressionLevel(0..9)` 控制 ZIP 压缩级别，0 表示不压缩，默认沿用 JDK 设置。固定宽度大报表可用 `sampleMemoryLimitMB(0)` 拒绝仍生效的旧采样配置。正数按 MiB 约束同时打开的表格样本估算量，计入行、单元格与文本长度，回放结束后归还预算。JVM 自身开销、调用方数据、数据库驱动、样式和输出缓冲不计入。超过预算会停止导出，要求文件完整时使用路径输出。

## INI 列配置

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

用 `columnProfiles(ColumnProfile.load("global.ini"), ColumnProfile.load("local.ini"))` 加载 UTF-8 文件。未分节的条目属于全局，支持空行、# 或分号开头的整行注释。格式串内双引号可写两遍或加反斜杠。vertical 支持 top、middle、bottom。非法宽度、重复键、未知属性、引号错误会报告文件和行号。配置不会自动重载。

全名匹配忽略大小写，连续空格、制表、换行折叠为一个空格。若要完全忽略空白，使用 `ColumnProfile.load(path, ColumnProfile.Whitespace.REMOVE)`。保留原始表头。匹配歧义报错，无匹配的配置忽略。工作表名忽略大小写，分页后名字含页号后缀。

属性逐项合并。同一作用域下，精确 @ID 优先于表头。同一文件依次应用 [global]、逻辑表名 [Details] 和实际页名 [Details 2]，后加载的文件再覆盖。**迁移提示** 自动分页会继承逻辑表名下的配置，需要例外时使用具体页名覆盖。Java 主题、字段、单元格依次覆盖 INI，显式 false、General 和自动宽度均生效。Java 物理列宽优于 INI，按 ID 指定的宽度优于字段宽度。对齐、换行、粗体和数字格式只影响数据行。原生 Excel 格式不会把文本转换成日期。

见 [report.ini](../examples/report.ini)。`auto` 等价于 `auto(100,8,60)`，依次是采样行数、最小字符宽度、最大字符宽度。`width=auto(50,10,32)` 在各页独立采样。Java 固定宽度会抑制对应列的 INI 采样。缓存预算按最大有效采样行数乘整表列数计算。

支持 `hidden`、`visible`、`hidden=true`、`visible=false`。优先级从低到高依次为 INI、列组、字段、`columnHidden("id",false)`、物理列范围 `hideColumns(2,4)` 或 `columnHidden(2,4,false)`。同一物理列的有效配置冲突会报错。隐藏列仍包含数据。需要完全排除时用 `whenField(allowed, () -> field("Name", String::toString))`，条件为假时工厂也不会执行。

## 类型、规则和输出

- `style().color("navy").bold(true)` 创建不可变样式。用 `derive(style().bold(false))` 覆盖属性，`workbook(...).theme(base)` 设置数据区默认样式。
- 普通文本按字面值写入，超过 15 位有效数字的编号应使用文本。日期按 Excel 1900 系统写入。用 `Cell.formula(expression,cached)` 写可信公式，`Cell.formulaLink` 或 `Cell.nativeLink` 写链接。XLSB 只支持部分公式语法。
- `Dropdown.of(...).shared()` 可复用 veryHidden 数据源。用 `enabledWhen`、`validation`、`conditionalFormat` 实现无宏联动。校验范围不可重叠。工作表保护限制编辑，文件打开密码由 `encrypt` 设置。至少保留一张可见表，仅可激活可见表。
- `write(path)`、`write(stream)` 返回 ExportStats，`writeTo` 无返回值。`progress` 节流通知进度和收尾阶段。行数包括表头，字节数按加密前的压缩包计算。
- `cancellationCheck(Runnable)` 仅调用传入的无参无返回值检查。由调用方判断标志或中断并抛出异常。阻塞调用、JDBC 和用户回调可能延迟退出。[停机示例](../examples/ManagedExports.java) 演示停止接单和限时等待。
- 路径输出先写同目录临时文件，发布前最后检查。优先原子替换，不支持时普通移动。调用方持有输出流和数据源，失败后丢弃已输出字节。STREAMING 直接输出，TEMP_FILE 暂存后传输，MEMORY 全量缓冲。`stage()` 的返回值需要关闭。
- 大型 XLSB 直接写流时可能没有尺寸记录，pyxlsb 和 Calamine 可能读取失败。可指定 `usedRange` 或选 TEMP_FILE。未加密 XLSB 路径输出自动暂存压缩行以填入准确尺寸。
- 单表最多 1,048,576 行、16,384 列。文本上限 32,767 个 UTF-16 单元。工作簿最多 10,000 种样式、512 种字体、200 种自定义格式。每表最多 100,000 个合并区域、65,530 个原生链接。不同 XLSB 富文本、样式和合并信息仍会增加内存。
