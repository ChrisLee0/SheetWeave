# SheetWeave · XML 与 SCSS 参考手册

**简体中文** · [English](Template-Reference.md) · 0.1.0-SNAPSHOT · XLSX / XLSB

[快速上手](#start) · [标签](#tags) · [属性](#attributes) · [选择器](#selectors) · [样式属性](#scss) · [绑定](#values) · [组件](#components)

按标签查完整属性表，或从属性反查可用标签。每个标签都能跳到父级与子级。除完整根元素示例外，代码均为局部片段。

<a id="start"></a>

## 快速上手

将以下 UTF-8 文件放到类路径。sw 绑定 urn:sheetweave。table、tr、th、td、span、a 等普通元素不带 sw 命名空间。名称区分大小写。

**orders.sw.xml**

```xml
<sw:workbook xmlns:sw="urn:sheetweave">
  <sw:sheet name="Orders" freeze-rows="1" auto-filter="true">
    <table class="report" odd-background="#EAF3FF">
      <thead><tr><th width="22">Team</th><th width="18">Amount</th></tr></thead>
      <tbody>
        <tr sw:each="r : rows" sw:if="r.visible">
          <td indent="1" textAlign="left" sw:value="r.name"/>
          <td class="money" sw:value="r.amount"/>
        </tr>
      </tbody>
    </table>
  </sw:sheet>
</sw:workbook>
```

**orders.sw.scss**

```scss
.report {
  th, td { border-color: #94A8BC; vertical-align: middle; }
  th { background-color: #163752; color: white; font-weight: bold; }
  td.money {
    text-align: right;
    -excel-number-format: "#,##0.00";
    &.loss { color: #B42318; }
  }
}
```

每份布局保留一个缓存对象。rows 绑定含 name、amount 和 visible 的可迭代记录。仅显式加上 loss 类才命中 .loss。样式文件名由代码指定。

```java
private static final TemplateCache REPORT =
    TemplateCache.resources("orders.sw.xml", "orders.sw.scss");

public void export(Iterable<?> rows, java.nio.file.Path output) throws java.io.IOException {
    REPORT.render().bind("rows", rows).writeTo(output);
}
```

调试时使用 TemplateCache.files(xmlPath, scssPath) 并调用 debug(true)。clear() 释放缓存引用。每次 render 都有独立绑定。

<a id="tags"></a>

## XML 标签索引

| 元素 | 必填属性 | 用途 |
| --- | --- | --- |
| [`sw:workbook`](#sw-workbook) | — | 工作簿根节点 |
| [`sw:property`](#sw-property) | `name`, `value` | 写入工作簿自定义字符串属性 |
| [`sw:sheet`](#sw-sheet) | `name` | 创建工作表 |
| [`sw:text`](#sw-text) | — | 独占一行，支持文本或类型化值 |
| [`sw:spacer`](#sw-spacer) | — | 插入空行，隐藏时不占行 |
| [`sw:horizontal`](#sw-horizontal) | — | 并排输出至少一栏 |
| [`sw:lane`](#sw-lane) | `columns` | 预留固定列数，子块和合并范围不能越过栏边界 |
| [`table`](#table) | — | 按文档顺序排列行和分区 |
| [`thead`](#thead) | — | 组织表头行 |
| [`tbody`](#tbody) | — | 组织正文行 |
| [`tfoot`](#tfoot) | — | 组织合计或说明行 |
| [`tr`](#tr) | — | 写一行或遍历非空引用的 Iterable 或数组 |
| [`th`](#th) | — | 表头格 |
| [`td`](#td) | — | 数据格 |
| [`sw:details`](#sw-details) | `data` | 至少声明一列，自动生成一行表头及每条记录的明细行 |
| [`sw:column`](#sw-column) | `header`, `field` | 同时定义标题和取值，按声明顺序输出 |
| [`span`](#span) | — | 生成富文本片段 |
| [`sw:out`](#sw-out) | `value` | 插入文本，null 不输出字符 |
| [`sw:choose`](#sw-choose) | — | 按顺序判断至少一个 when，末尾可加一个 otherwise |
| [`sw:when`](#sw-when) | `test` | 第一个满足条件的分支输出混合文本 |
| [`sw:otherwise`](#sw-otherwise) | — | 提供兜底文本 |
| [`a`](#a) | — | 必须且只能指定一种地址 |
| [`sw:conditional-format`](#sw-conditional-format) | `range`, `formula`, `class` | 公式成立时改变颜色 |
| [`sw:validation`](#sw-validation) | `range`, `formula` | 拒绝不符合条件的手动输入 |
| [`sw:dropdown`](#sw-dropdown) | `range`, `options` | 为固定区域添加列表验证，不写数据 |
| [`sw:ignore-error`](#sw-ignore-error) | — | 隐藏 Excel 检查提示 |
| [`sw:component`](#sw-component) | — | 独立注册的布局根元素 |
| [`sw:props`](#sw-props) | — | 集中声明一次组件参数，同名参数不可重复 |
| [`sw:prop`](#sw-prop) | `name` | 声明类型化参数 |
| [`sw:slot`](#sw-slot) | — | 在组件内声明唯一插槽 |
| [`sw:fill`](#sw-fill) | `name` | 在 XML 组件调用中为命名插槽填充一次 |
| [`ui:*`](#ui-custom) | — | 将星号替换为 urn:components 下注册的名称 |

<a id="attributes"></a>

## 属性反查

点击右栏标签直接跳到对应属性行。同名属性在不同标签中的含义可能不同。

| 名称 | 适用标签 |
| --- | --- |
| `active` | [`sw:sheet`](#sw-sheet--active) |
| `align` | [`sw:column`](#sw-column--align) |
| `allowBlank` | [`sw:validation`](#sw-validation--allowblank) |
| `auto-filter` | [`sw:sheet`](#sw-sheet--auto-filter) |
| `backgroundColor` | [`th`](#th--backgroundcolor), [`td`](#td--backgroundcolor) |
| `bold` | [`th`](#th--bold), [`td`](#td--bold) |
| `class` | [`sw:workbook`](#sw-workbook--class), [`sw:sheet`](#sw-sheet--class), [`sw:text`](#sw-text--class), [`sw:spacer`](#sw-spacer--class), [`table`](#table--class), [`thead`](#thead--class), [`tbody`](#tbody--class), [`tfoot`](#tfoot--class), [`tr`](#tr--class), [`th`](#th--class), [`td`](#td--class), [`sw:details`](#sw-details--class), [`sw:column`](#sw-column--class), [`span`](#span--class), [`sw:out`](#sw-out--class), [`sw:choose`](#sw-choose--class), [`sw:when`](#sw-when--class), [`sw:otherwise`](#sw-otherwise--class), [`a`](#a--class), [`sw:conditional-format`](#sw-conditional-format--class) |
| `colspan` | [`th`](#th--colspan), [`td`](#td--colspan) |
| `columns` | [`sw:lane`](#sw-lane--columns) |
| `data` | [`sw:details`](#sw-details--data), [`ui:*`](#ui-custom--data) |
| `default` | [`sw:prop`](#sw-prop--default) |
| `dropdown` | [`sw:column`](#sw-column--dropdown) |
| `enabledWhen` | [`sw:dropdown`](#sw-dropdown--enabledwhen) |
| `errorMessage` | [`sw:validation`](#sw-validation--errormessage) |
| `errorTitle` | [`sw:validation`](#sw-validation--errortitle) |
| `even-background` | [`table`](#table--even-background), [`sw:details`](#sw-details--even-background) |
| `even-color` | [`table`](#table--even-color), [`sw:details`](#sw-details--even-color) |
| `field` | [`sw:column`](#sw-column--field) |
| `filter-header` | [`sw:sheet`](#sw-sheet--filter-header) |
| `fontSize` | [`th`](#th--fontsize), [`td`](#td--fontsize) |
| `format` | [`sw:text`](#sw-text--format), [`th`](#th--format), [`td`](#td--format), [`sw:column`](#sw-column--format) |
| `formula` | [`sw:conditional-format`](#sw-conditional-format--formula), [`sw:validation`](#sw-validation--formula) |
| `freeze-cols` | [`sw:sheet`](#sw-sheet--freeze-cols) |
| `freeze-rows` | [`sw:sheet`](#sw-sheet--freeze-rows) |
| `gap` | [`sw:horizontal`](#sw-horizontal--gap) |
| `header` | [`sw:column`](#sw-column--header) |
| `header-class` | [`sw:column`](#sw-column--header-class) |
| `header-height` | [`sw:details`](#sw-details--header-height) |
| `height` | [`sw:text`](#sw-text--height), [`tr`](#tr--height) |
| `href` | [`sw:column`](#sw-column--href), [`a`](#a--href) |
| `href-template` | [`sw:column`](#sw-column--href-template), [`a`](#a--href-template) |
| `id` | [`sw:workbook`](#sw-workbook--id), [`sw:sheet`](#sw-sheet--id), [`sw:text`](#sw-text--id), [`sw:spacer`](#sw-spacer--id), [`table`](#table--id), [`thead`](#thead--id), [`tbody`](#tbody--id), [`tfoot`](#tfoot--id), [`tr`](#tr--id), [`th`](#th--id), [`td`](#td--id), [`sw:details`](#sw-details--id), [`span`](#span--id), [`sw:out`](#sw-out--id), [`sw:choose`](#sw-choose--id), [`sw:when`](#sw-when--id), [`sw:otherwise`](#sw-otherwise--id), [`a`](#a--id) |
| `indent` | [`th`](#th--indent), [`td`](#td--indent) |
| `italic` | [`th`](#th--italic), [`td`](#td--italic) |
| `name` | [`sw:property`](#sw-property--name), [`sw:sheet`](#sw-sheet--name), [`sw:prop`](#sw-prop--name), [`sw:slot`](#sw-slot--name), [`sw:fill`](#sw-fill--name) |
| `odd-background` | [`table`](#table--odd-background), [`sw:details`](#sw-details--odd-background) |
| `odd-color` | [`table`](#table--odd-color), [`sw:details`](#sw-details--odd-color) |
| `options` | [`sw:dropdown`](#sw-dropdown--options) |
| `prop-name` | [`ui:*`](#ui-custom--prop-name) |
| `protect` | [`sw:sheet`](#sw-sheet--protect) |
| `protect-with` | [`sw:sheet`](#sw-sheet--protect-with) |
| `range` | [`sw:dropdown`](#sw-dropdown--range), [`sw:ignore-error`](#sw-ignore-error--range), [`sw:conditional-format`](#sw-conditional-format--range), [`sw:validation`](#sw-validation--range) |
| `required` | [`sw:prop`](#sw-prop--required) |
| `row-height` | [`sw:details`](#sw-details--row-height) |
| `rows` | [`sw:spacer`](#sw-spacer--rows) |
| `rowspan` | [`th`](#th--rowspan), [`td`](#td--rowspan) |
| `selectLockedCells` | [`sw:sheet`](#sw-sheet--selectlockedcells) |
| `show-grid-lines` | [`sw:sheet`](#sw-sheet--show-grid-lines) |
| `span` | [`sw:text`](#sw-text--span) |
| `sw:each` | [`tr`](#tr--sw-each) |
| `sw:href` | [`a`](#a--sw-href) |
| `sw:if` | [`sw:text`](#sw-text--sw-if), [`sw:spacer`](#sw-spacer--sw-if), [`sw:horizontal`](#sw-horizontal--sw-if), [`table`](#table--sw-if), [`thead`](#thead--sw-if), [`tbody`](#tbody--sw-if), [`tfoot`](#tfoot--sw-if), [`tr`](#tr--sw-if), [`sw:details`](#sw-details--sw-if), [`ui:*`](#ui-custom--sw-if) |
| `sw:index` | [`tr`](#tr--sw-index) |
| `sw:span` | [`sw:text`](#sw-text--sw-span) |
| `sw:value` | [`sw:text`](#sw-text--sw-value), [`th`](#th--sw-value), [`td`](#td--sw-value), [`a`](#a--sw-value) |
| `test` | [`sw:when`](#sw-when--test) |
| `textAlign` | [`th`](#th--textalign), [`td`](#td--textalign) |
| `type` | [`sw:column`](#sw-column--type), [`a`](#a--type), [`sw:ignore-error`](#sw-ignore-error--type), [`sw:prop`](#sw-prop--type) |
| `used-range` | [`sw:sheet`](#sw-sheet--used-range) |
| `value` | [`sw:property`](#sw-property--value), [`sw:out`](#sw-out--value) |
| `verticalAlign` | [`th`](#th--verticalalign), [`td`](#td--verticalalign) |
| `visibility` | [`sw:sheet`](#sw-sheet--visibility) |
| `width` | [`th`](#th--width), [`sw:column`](#sw-column--width) |
| `width-pixels` | [`th`](#th--width-pixels), [`sw:column`](#sw-column--width-pixels) |
| `width-raw` | [`th`](#th--width-raw), [`sw:column`](#sw-column--width-raw) |
| `widths` | [`sw:sheet`](#sw-sheet--widths) |
| `widths-pixels` | [`sw:sheet`](#sw-sheet--widths-pixels) |
| `widths-raw` | [`sw:sheet`](#sw-sheet--widths-raw) |

<a id="values"></a>

## 绑定、条件与单位

路径如 r.owner.name 对应 Map 键或公开的 JavaBean getter。末级 null 写空白。缺少键、中间对象为 null 会报错。支持引号字符串、十进制数、true、false 和 null。

条件支持布尔值、前置 ! 或单次比较。大小比较要求数值。XML 中小于号和与号需转义。复合逻辑和算术请在绑定前计算。

```text
==   !=   >   >=   <   <=
```

XML 布尔值接受 true、false、1、0。标识符以英文字母或下划线开头，后接英文字母、数字或下划线。A1 范围最大到 XFD1048576。列宽应在循环行前声明。同一物理列的宽度定义冲突会报错。

<a id="components"></a>

## 注册组件

把定义保存为 Section.sw.xml。title 属于组件参数，footer 里的表达式在调用方求值。

```xml
<sw:component xmlns:sw="urn:sheetweave">
  <sw:props><sw:prop name="title" required="true"/></sw:props>
  <sw:text sw:value="title"/>
  <sw:slot/>
  <sw:slot name="footer"/>
</sw:component>
```

```xml
<sw:workbook xmlns:sw="urn:sheetweave" xmlns:ui="urn:components">
  <sw:sheet name="Summary">
    <ui:Section title="Sales">
      <sw:text>Orders</sw:text>
      <sw:fill name="footer"><sw:text sw:value="note"/></sw:fill>
    </ui:Section>
  </sw:sheet>
</sw:workbook>
```

```java
CompiledTemplate plan = SheetWeave.create()
    .componentResource("Section", "Section.sw.xml")
    .templateResource("Summary.sw.xml").compile();
byte[] bytes = plan.render("note", "Reviewed").build();
```

<a id="selectors"></a>

## SCSS 选择器与优先级

| 选择器 | 含义 |
| --- | --- |
| `*` | 所有样式节点 |
| `sheet, text` | 不带 sw 前缀的标签名 |
| `.money` | 类 |
| `#note` | 标识符 |
| `td.money.loss` | 同时有两个类的 td |
| `thead th` | 任意深度的后代 |
| `th, td` | 选择器列表 |
| `.report { td { color: navy; } }` | 嵌套后代 |
| `td { &.loss { color: red; } }` | 嵌套中用一个前置 & 引用父选择器 |

先继承允许继承的属性，再依次比较 ID、类、标签的数量，同优先级后写覆盖前写。格子属性覆盖对应规则。隔行色覆盖正文 SCSS 颜色，显式 backgroundColor 又优先于隔行底色。片段字体用 span 设置。

使用 /* 注释 */ 和分号分隔声明。不支持变量、导入、伪类、子组合器、属性选择器、!important 或 XML style 字符串。颜色支持 #RRGGBB、rgb(0, 128, 255) 和 navy 等不透明 CSS 颜色名。

[条件格式](#sw-conditional-format) 使用独立的类，匹配时没有父节点。只支持 `background-color` 和 `color`。

<a id="scss"></a>

## SCSS 属性表

| 属性 | 继承 | 示例 | 取值与行为 |
| --- | --- | --- | --- |
| <a id="css-font-family"></a>`font-family` | 是 | `Calibri` | 单个字体名，含空格建议加引号。默认 Calibri。 |
| <a id="css-font-size"></a>`font-size` | 是 | `12pt` | 1pt–409pt，整数磅，默认 11pt。样式表中必须带 pt。 |
| <a id="css-font-weight"></a>`font-weight` | 是 | `bold` | normal（默认）或 bold，不支持数字字重。 |
| <a id="css-font-style"></a>`font-style` | 是 | `italic` | normal（默认）或 italic。 |
| <a id="css-color"></a>`color` | 是 | `navy` | 文字颜色，省略沿用默认颜色。 |
| <a id="css-background-color"></a>`background-color` | 否 | `#EAF3FF` | 纯色填充，默认无填充。直接作用于 th 或 td。 |
| <a id="css-text-align"></a>`text-align` | 是 | `right` | left、center 或 right。省略使用 Excel 常规对齐。 |
| <a id="css-vertical-align"></a>`vertical-align` | 否 | `middle` | top、middle 或 bottom，SCSS 垂直居中写 middle。默认 bottom。 |
| <a id="css-indent"></a>`indent` | 否 | `2` | 缩进 0–250 级，默认 0。避免与居中同时使用。 |
| <a id="css-border-style"></a>`border-style` | 否 | `thin` | none、thin、medium、thick、dashed、dotted 或 double。未设任何边框属性时无边框。 |
| <a id="css-border-color"></a>`border-color` | 否 | `rgb(30, 90, 140)` | 有边框时默认黑色。仅指定颜色会产生 thin 边框。 |
| <a id="css--excel-number-format"></a>`-excel-number-format` | 否 | `"#,##0.00"` | Excel 显示格式。含分号时加引号。不改变原始数据类型。 |
| <a id="css--excel-date-format"></a>`-excel-date-format` | 否 | `"yyyy-mm-dd"` | 与 -excel-number-format 共用同一个键。请绑定日期类型。 |
| <a id="css--excel-wrap-text"></a>`-excel-wrap-text` | 否 | `true` | true 或 false（默认）。需要稳定换行效果时另设行高。 |
| <a id="css--excel-locked"></a>`-excel-locked` | 否 | `false` | true（默认）或 false。工作表启用保护后才限制编辑。 |

[快速上手](#start) · [标签](#tags) · [属性](#attributes) · [选择器](#selectors) · [样式属性](#scss) · [绑定](#values) · [组件](#components)

<a id="sw-workbook"></a>

## `<sw:workbook>`

工作簿根节点。先声明全部文档属性，再写至少一张工作表。

**父级** 文档根节点

**子级** [`sw:property`](#sw-property), [`sw:sheet`](#sw-sheet)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-workbook--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="sw-workbook--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |

```xml
<sw:workbook xmlns:sw="urn:sheetweave"><sw:sheet name="Sales"/></sw:workbook>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-workbook)

<a id="sw-property"></a>

## `<sw:property>`

写入工作簿自定义字符串属性。使用唯一名称。

**父级** [`sw:workbook`](#sw-workbook)

**子级** 无

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-property--name"></a>`name` | 必填 | `Source` | 非空白，最多 255 字符。同名覆盖，仅大小写不同会报错。 |
| <a id="sw-property--value"></a>`value` | 必填 | `ERP` | 固定字符串，允许空串。 |

```xml
<sw:property name="Source" value="Orders"/>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-property)

<a id="sw-sheet"></a>

## `<sw:sheet>`

创建工作表。布局块从上到下按声明顺序输出，验证和错误提示规则不消耗行。

**父级** [`sw:workbook`](#sw-workbook)

**子级** [`sw:text`](#sw-text), [`sw:spacer`](#sw-spacer), [`table`](#table), [`sw:details`](#sw-details), [`sw:horizontal`](#sw-horizontal), [`sw:slot`](#sw-slot), [`ui:*`](#ui-custom), [`sw:conditional-format`](#sw-conditional-format), [`sw:validation`](#sw-validation), [`sw:dropdown`](#sw-dropdown), [`sw:ignore-error`](#sw-ignore-error)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-sheet--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="sw-sheet--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="sw-sheet--name"></a>`name` | 必填 | `Orders` | 1–31 字符，忽略大小写后唯一。禁用 [ ] : * ? / 和反斜杠。 |
| <a id="sw-sheet--visibility"></a>`visibility` | 可选 | `veryHidden` | visible（默认）、hidden 或 veryHidden。至少保留一张可见表。只有普通隐藏表会出现在 Excel 取消隐藏列表中。 |
| <a id="sw-sheet--active"></a>`active` | 可选 | `true` | 布尔值，默认 false。最多指定一张可见活动表。未指定时打开第一张可见表。 |
| <a id="sw-sheet--used-range"></a>`used-range` | 可选 | `A1:C51` | 必须等于实际输出区域。尺寸未知时省略。 |
| <a id="sw-sheet--widths"></a>`widths` | 可选 | `20,14.5` | 逗号分隔显示字符宽度，大于 0 且不超过 254.29。三种单位互斥。 |
| <a id="sw-sheet--widths-pixels"></a>`widths-pixels` | 可选 | `145,89` | 逗号分隔含边距的整数像素，1–1785。三种单位互斥。 |
| <a id="sw-sheet--widths-raw"></a>`widths-raw` | 可选 | `21,12.5` | 逗号分隔 OOXML 原始列宽，大于 0 且不超过 255。三种单位互斥。 |
| <a id="sw-sheet--show-grid-lines"></a>`show-grid-lines` | 可选 | `false` | 布尔值，默认显示。和单元格边框独立。 |
| <a id="sw-sheet--protect"></a>`protect` | 可选 | `true` | 布尔值，默认关闭。开启无密码工作表保护，与 protect-with 互斥。 |
| <a id="sw-sheet--protect-with"></a>`protect-with` | 可选 | `editKey` | 绑定字符串密码的根变量名，与 protect 互斥。文件加密需另行设置。 |
| <a id="sw-sheet--selectlockedcells"></a>`selectLockedCells` | 可选 | `false` | 默认 true。false 需开启 protect 或 protect-with，跳过静态锁定格。用 `-excel-locked: false` 解锁输入格。 |
| <a id="sw-sheet--auto-filter"></a>`auto-filter` | 可选 | `A3:D90` | true 覆盖已写区域，也可填包含表头的矩形。省略关闭。与 filter-header 互斥。 |
| <a id="sw-sheet--filter-header"></a>`filter-header` | 可选 | `3` | 从 1 开始的表头行号，筛选到最后一行。与 auto-filter 互斥。 |
| <a id="sw-sheet--freeze-rows"></a>`freeze-rows` | 可选 | `2` | 冻结顶部 1–1,048,575 行，省略不冻结。 |
| <a id="sw-sheet--freeze-cols"></a>`freeze-cols` | 可选 | `1` | 冻结左侧 1–16,383 列，省略不冻结。 |

```xml
<sw:sheet name="Sales" active="true" widths="24,15" freeze-rows="1" auto-filter="true"><sw:text>Sales</sw:text></sw:sheet>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-sheet)

<a id="sw-text"></a>

## `<sw:text>`

独占一行，支持文本或类型化值。固定与动态跨度二选一。链接必须独占单元格。

**父级** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**子级** [`a`](#a), [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-text--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="sw-text--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="sw-text--sw-if"></a>`sw:if` | 可选 | `!hidden` | 布尔值或比较式，默认显示。循环行按记录判断。 |
| <a id="sw-text--format"></a>`format` | 可选 | `#,##0.00` | Excel 显示格式，例如 yyyy-mm-dd。覆盖样式表，不把字符串转换成数字。 → [`-excel-number-format`](#css--excel-number-format) |
| <a id="sw-text--sw-value"></a>`sw:value` | 可选 | `r.amount` | 保留类型的表达式，标签内容必须留空。末级 null 写空格子。 |
| <a id="sw-text--span"></a>`span` | 可选 | `3` | 横跨 1–16,384 列，默认 1。与 sw:span 互斥。 |
| <a id="sw-text--sw-span"></a>`sw:span` | 可选 | `columns` | 返回可用宽度内正整数的表达式。与 span 互斥。 |
| <a id="sw-text--height"></a>`height` | 可选 | `24` | 行高，1–409 整数磅，省略沿用工作表默认值。 |

```xml
<sw:text span="2" height="26">Total: <sw:out value="total"/></sw:text>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-text)

<a id="sw-spacer"></a>

## `<sw:spacer>`

插入空行，隐藏时不占行。没有可呈现样式的单元格。

**父级** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**子级** 无

XSD 接受 id 和 class，但该节点没有独立的样式解析。需要控制文字样式时请给外层 span 或单元格加类。

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-spacer--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="sw-spacer--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="sw-spacer--sw-if"></a>`sw:if` | 可选 | `!hidden` | 布尔值或比较式，默认显示。循环行按记录判断。 |
| <a id="sw-spacer--rows"></a>`rows` | 可选 | `2` | 空行数 1–1,048,576，默认 1。 |

```xml
<sw:spacer rows="2" sw:if="showGap"/>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-spacer)

<a id="sw-horizontal"></a>

## `<sw:horizontal>`

并排输出至少一栏。最长栏决定下一个块的起始行。含间隔的总宽度不得超过 16,384 列。

**父级** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**子级** [`sw:lane`](#sw-lane)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-horizontal--gap"></a>`gap` | 可选 | `1` | 栏间空列数，非负整数，默认 0。 |
| <a id="sw-horizontal--sw-if"></a>`sw:if` | 可选 | `!hidden` | 布尔值或比较式，默认显示。循环行按记录判断。 |

```xml
<sw:horizontal gap="1"><sw:lane columns="2"><sw:text>Left</sw:text></sw:lane><sw:lane columns="1"><sw:text>Right</sw:text></sw:lane></sw:horizontal>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-horizontal)

<a id="sw-lane"></a>

## `<sw:lane>`

预留固定列数，子块和合并范围不能越过栏边界。

**父级** [`sw:horizontal`](#sw-horizontal)

**子级** [`sw:text`](#sw-text), [`sw:spacer`](#sw-spacer), [`table`](#table), [`sw:details`](#sw-details), [`sw:horizontal`](#sw-horizontal), [`sw:slot`](#sw-slot), [`ui:*`](#ui-custom)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-lane--columns"></a>`columns` | 必填 | `3` | 分栏占用的列数，1–16,384。 |

```xml
<sw:lane columns="2"><sw:text span="2">Team</sw:text></sw:lane>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-lane)

<a id="table"></a>

## `<table>`

按文档顺序排列行和分区。隔行颜色作用于 tbody 和 table 直属行中的 td。

**父级** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**子级** [`thead`](#thead), [`tbody`](#tbody), [`tfoot`](#tfoot), [`tr`](#tr)

table 直属的 tr 也参与隔行着色，thead 和 tfoot 不参与。

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="table--odd-background"></a>`odd-background` | 可选 | `#EAF3FF` | 奇数可见正文行的背景色。首条可见行为奇数行。 |
| <a id="table--even-background"></a>`even-background` | 可选 | `#EAF3FF` | 偶数可见正文行的背景色。首条可见行为奇数行。 |
| <a id="table--odd-color"></a>`odd-color` | 可选 | `navy` | 奇数可见正文行的文字颜色。首条可见行为奇数行。 |
| <a id="table--even-color"></a>`even-color` | 可选 | `navy` | 偶数可见正文行的文字颜色。首条可见行为奇数行。 |
| <a id="table--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="table--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="table--sw-if"></a>`sw:if` | 可选 | `!hidden` | 布尔值或比较式，默认显示。循环行按记录判断。 |

```xml
<table odd-background="#EAF3FF"><tbody><tr><td>North</td></tr></tbody></table>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#table)

<a id="thead"></a>

## `<thead>`

组织表头行。隐藏分区将隐藏全部子行。冻结需在工作表上设置。

**父级** [`table`](#table)

**子级** [`tr`](#tr)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="thead--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="thead--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="thead--sw-if"></a>`sw:if` | 可选 | `!hidden` | 布尔值或比较式，默认显示。循环行按记录判断。 |

```xml
<thead><tr><th>Team</th></tr></thead>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#thead)

<a id="tbody"></a>

## `<tbody>`

组织正文行。第一条可见正文行使用奇数行颜色。

**父级** [`table`](#table)

**子级** [`tr`](#tr)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="tbody--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="tbody--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="tbody--sw-if"></a>`sw:if` | 可选 | `!hidden` | 布尔值或比较式，默认显示。循环行按记录判断。 |

```xml
<tbody><tr sw:each="r : rows"><td sw:value="r.name"/></tr></tbody>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#tbody)

<a id="tfoot"></a>

## `<tfoot>`

组织合计或说明行。绑定已计算的汇总值或 Java 传入的公式。

**父级** [`table`](#table)

**子级** [`tr`](#tr)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="tfoot--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="tfoot--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="tfoot--sw-if"></a>`sw:if` | 可选 | `!hidden` | 布尔值或比较式，默认显示。循环行按记录判断。 |

```xml
<tfoot><tr><td sw:value="total"/></tr></tfoot>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#tfoot)

<a id="tr"></a>

## `<tr>`

写一行或遍历非空引用的 Iterable 或数组。先编号再过滤。上方跨行格占用的列无需补空格。

**父级** [`table`](#table), [`thead`](#thead), [`tbody`](#tbody), [`tfoot`](#tfoot)

**子级** [`th`](#th), [`td`](#td)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="tr--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="tr--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="tr--sw-if"></a>`sw:if` | 可选 | `!hidden` | 布尔值或比较式，默认显示。循环行按记录判断。 |
| <a id="tr--height"></a>`height` | 可选 | `24` | 行高，1–409 整数磅，省略沿用工作表默认值。 |
| <a id="tr--sw-each"></a>`sw:each` | 可选 | `r : rows` | 别名、冒号、数据源表达式。空集合不输出行。 |
| <a id="tr--sw-index"></a>`sw:index` | 可选 | `i` | 配合循环使用，不能和记录别名相同。i.index 从 0 起，i.number 从 1 起。i.first、i.even 是布尔值。 |

```xml
<tr sw:each="r : rows" sw:index="i" sw:if="r.visible"><td sw:value="i.number"/><td sw:value="r.name"/></tr>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#tr)

<a id="th"></a>

## `<th>`

表头格。支持 td 的所有属性，另有三种互斥的宽度单位。强调样式需显式指定。

**父级** [`tr`](#tr)

**子级** [`a`](#a), [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="th--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="th--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="th--format"></a>`format` | 可选 | `#,##0.00` | Excel 显示格式，例如 yyyy-mm-dd。覆盖样式表，不把字符串转换成数字。 → [`-excel-number-format`](#css--excel-number-format) |
| <a id="th--sw-value"></a>`sw:value` | 可选 | `r.amount` | 保留类型的表达式，标签内容必须留空。末级 null 写空格子。 |
| <a id="th--textalign"></a>`textAlign` | 可选 | `center` | left、center 或 right，覆盖 text-align。 → [`text-align`](#css-text-align) |
| <a id="th--verticalalign"></a>`verticalAlign` | 可选 | `center` | top、center、middle 或 bottom。center 和 middle 都表示垂直居中。 → [`vertical-align`](#css-vertical-align) |
| <a id="th--backgroundcolor"></a>`backgroundColor` | 可选 | `#EAF3FF` | 不透明颜色，覆盖 SCSS 与隔行底色。 → [`background-color`](#css-background-color) |
| <a id="th--bold"></a>`bold` | 可选 | `true` | 布尔值，false 可取消继承的粗体。 → [`font-weight`](#css-font-weight) |
| <a id="th--italic"></a>`italic` | 可选 | `false` | 布尔值，false 可取消继承的斜体。 → [`font-style`](#css-font-style) |
| <a id="th--fontsize"></a>`fontSize` | 可选 | `14` | 1–409 整数磅，pt 后缀可省略。 → [`font-size`](#css-font-size) |
| <a id="th--indent"></a>`indent` | 可选 | `2` | Excel 缩进级别 0–250，建议配合左对齐或右对齐。 → [`indent`](#css-indent) |
| <a id="th--rowspan"></a>`rowspan` | 可选 | `2` | 含当前行的总行数，1–1,048,576，默认 1。 |
| <a id="th--colspan"></a>`colspan` | 可选 | `3` | 含当前格的总列数，1–16,384，默认 1。 |
| <a id="th--width"></a>`width` | 可选 | `18.5` | 显示字符宽度，大于 0 且不超过 254.29。三选一。合并表头对覆盖的每列设置相同宽度。 |
| <a id="th--width-pixels"></a>`width-pixels` | 可选 | `145` | 整数像素，1–1785。与 width、width-raw 互斥。 |
| <a id="th--width-raw"></a>`width-raw` | 可选 | `20` | OOXML 原始宽度，大于 0 且不超过 255。与 width、width-pixels 互斥。 |

```xml
<th width="22" textAlign="center" verticalAlign="center" bold="true">Team</th>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#th)

<a id="td"></a>

## `<td>`

数据格。类型化绑定、混合文本、单个链接三选一。条件显示时保留格子以免错列。

**父级** [`tr`](#tr)

**子级** [`a`](#a), [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="td--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="td--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="td--format"></a>`format` | 可选 | `#,##0.00` | Excel 显示格式，例如 yyyy-mm-dd。覆盖样式表，不把字符串转换成数字。 → [`-excel-number-format`](#css--excel-number-format) |
| <a id="td--sw-value"></a>`sw:value` | 可选 | `r.amount` | 保留类型的表达式，标签内容必须留空。末级 null 写空格子。 |
| <a id="td--textalign"></a>`textAlign` | 可选 | `center` | left、center 或 right，覆盖 text-align。 → [`text-align`](#css-text-align) |
| <a id="td--verticalalign"></a>`verticalAlign` | 可选 | `center` | top、center、middle 或 bottom。center 和 middle 都表示垂直居中。 → [`vertical-align`](#css-vertical-align) |
| <a id="td--backgroundcolor"></a>`backgroundColor` | 可选 | `#EAF3FF` | 不透明颜色，覆盖 SCSS 与隔行底色。 → [`background-color`](#css-background-color) |
| <a id="td--bold"></a>`bold` | 可选 | `true` | 布尔值，false 可取消继承的粗体。 → [`font-weight`](#css-font-weight) |
| <a id="td--italic"></a>`italic` | 可选 | `false` | 布尔值，false 可取消继承的斜体。 → [`font-style`](#css-font-style) |
| <a id="td--fontsize"></a>`fontSize` | 可选 | `14` | 1–409 整数磅，pt 后缀可省略。 → [`font-size`](#css-font-size) |
| <a id="td--indent"></a>`indent` | 可选 | `2` | Excel 缩进级别 0–250，建议配合左对齐或右对齐。 → [`indent`](#css-indent) |
| <a id="td--rowspan"></a>`rowspan` | 可选 | `2` | 含当前行的总行数，1–1,048,576，默认 1。 |
| <a id="td--colspan"></a>`colspan` | 可选 | `3` | 含当前格的总列数，1–16,384，默认 1。 |

```xml
<td textAlign="right" indent="1" format="#,##0.00" sw:value="r.amount"/>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#td)

<a id="sw-details"></a>

## `<sw:details>`

至少声明一列，自动生成一行表头及每条记录的明细行。SCSS 匹配生成的 table、thead th 和 tbody td。超大导出使用 Java 分页。

**父级** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**子级** [`sw:column`](#sw-column)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-details--data"></a>`data` | 必填 | `orders` | 绑定的 Iterable 或数组。每次渲染提供新的数据源。 |
| <a id="sw-details--header-height"></a>`header-height` | 可选 | `26` | 表头行高，1–409 整数磅。 |
| <a id="sw-details--row-height"></a>`row-height` | 可选 | `19` | 数据行高，1–409 整数磅。 |
| <a id="sw-details--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="sw-details--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="sw-details--sw-if"></a>`sw:if` | 可选 | `!hidden` | 布尔值或比较式，默认显示。循环行按记录判断。 |
| <a id="sw-details--odd-background"></a>`odd-background` | 可选 | `#EAF3FF` | 奇数可见正文行的背景色。首条可见行为奇数行。 |
| <a id="sw-details--even-background"></a>`even-background` | 可选 | `#EAF3FF` | 偶数可见正文行的背景色。首条可见行为奇数行。 |
| <a id="sw-details--odd-color"></a>`odd-color` | 可选 | `navy` | 奇数可见正文行的文字颜色。首条可见行为奇数行。 |
| <a id="sw-details--even-color"></a>`even-color` | 可选 | `navy` | 偶数可见正文行的文字颜色。首条可见行为奇数行。 |

```xml
<sw:details data="rows" row-height="20"><sw:column header="Team" field="name"/></sw:details>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-details)

<a id="sw-column"></a>

## `<sw:column>`

同时定义标题和取值，按声明顺序输出。路径相对单条记录，不加循环别名。

**父级** [`sw:details`](#sw-details)

**子级** 无

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-column--header"></a>`header` | 必填 | `Amount` | 固定表头文字，不解析字段路径。 |
| <a id="sw-column--dropdown"></a>`dropdown` | 可选 | `statuses` | 绑定 Dropdown、String[] 或字符串 Iterable，仅作用于数据行。 |
| <a id="sw-column--field"></a>`field` | 必填 | `owner.name` | 相对单条记录的路径。链接列用该值作为显示文本。 |
| <a id="sw-column--href"></a>`href` | 可选 | `owner.url` | 单条记录的地址字段，与 href-template 互斥。 |
| <a id="sw-column--href-template"></a>`href-template` | 可选 | `https://example.org/{id}` | 路径值按 UTF-8 百分号编码。循环内用 {r.id}，明细列用 {id}。与其他地址写法互斥。 |
| <a id="sw-column--type"></a>`type` | 可选 | `native` | 默认 formula 写 HYPERLINK，native 写原生链接并支持富文本。必须提供地址。 |
| <a id="sw-column--width"></a>`width` | 可选 | `18.5` | 显示字符宽度，大于 0 且不超过 254.29。三选一。合并表头对覆盖的每列设置相同宽度。 |
| <a id="sw-column--width-pixels"></a>`width-pixels` | 可选 | `145` | 整数像素，1–1785。与 width、width-raw 互斥。 |
| <a id="sw-column--width-raw"></a>`width-raw` | 可选 | `20` | OOXML 原始宽度，大于 0 且不超过 255。与 width、width-pixels 互斥。 |
| <a id="sw-column--class"></a>`class` | 可选 | `money` | 生成的 td 使用的类，多个类用空格分隔。 |
| <a id="sw-column--header-class"></a>`header-class` | 可选 | `heading` | 生成的 th 使用的类，多个类用空格分隔。 |
| <a id="sw-column--format"></a>`format` | 可选 | `#,##0.00` | Excel 显示格式，例如 yyyy-mm-dd。覆盖样式表，不把字符串转换成数字。 → [`-excel-number-format`](#css--excel-number-format) |
| <a id="sw-column--align"></a>`align` | 可选 | `right` | 仅数据格。left、center 或 right，覆盖 text-align。 → [`text-align`](#css-text-align) |

```xml
<sw:column header="Owner" field="owner.name" href="owner.url" width="22"/>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-column)

<a id="span"></a>

## `<span>`

生成富文本片段。可嵌套覆盖继承的字体属性。背景、边框和对齐应在外层格子设置。

**父级** [`sw:text`](#sw-text), [`a`](#a), [`th`](#th), [`td`](#td), [`span`](#span), [`sw:when`](#sw-when), [`sw:otherwise`](#sw-otherwise)

**子级** [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="span--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="span--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |

```xml
<span class="warning">Due <sw:out value="date"/></span>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#span)

<a id="sw-out"></a>

## `<sw:out>`

插入文本，null 不输出字符。单独设置样式时用 span 包裹。

**父级** [`sw:text`](#sw-text), [`a`](#a), [`th`](#th), [`td`](#td), [`span`](#span), [`sw:when`](#sw-when), [`sw:otherwise`](#sw-otherwise)

**子级** 无

XSD 接受 id 和 class，但该节点没有独立的样式解析。需要控制文字样式时请给外层 span 或单元格加类。

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-out--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="sw-out--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="sw-out--value"></a>`value` | 必填 | `r.name` | 转为文本输出的表达式。需要保留类型时在格子上用 sw:value。 |

```xml
<sw:out value="order.name"/>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-out)

<a id="sw-choose"></a>

## `<sw:choose>`

按顺序判断至少一个 when，末尾可加一个 otherwise。只求值命中分支中的内容。

**父级** [`sw:text`](#sw-text), [`a`](#a), [`th`](#th), [`td`](#td), [`span`](#span), [`sw:when`](#sw-when), [`sw:otherwise`](#sw-otherwise)

**子级** [`sw:when`](#sw-when), [`sw:otherwise`](#sw-otherwise)

XSD 接受 id 和 class，但该节点没有独立的样式解析。需要控制文字样式时请给外层 span 或单元格加类。

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-choose--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="sw-choose--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |

```xml
<sw:choose><sw:when test="paid">Paid</sw:when><sw:otherwise>Due</sw:otherwise></sw:choose>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-choose)

<a id="sw-when"></a>

## `<sw:when>`

第一个满足条件的分支输出混合文本。XML 中的小于号要转义。

**父级** [`sw:choose`](#sw-choose)

**子级** [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

XSD 接受 id 和 class，但该节点没有独立的样式解析。需要控制文字样式时请给外层 span 或单元格加类。

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-when--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="sw-when--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="sw-when--test"></a>`test` | 必填 | `r.amount >= 100` | 布尔值或单个比较式，命中首个为真的分支。 |

```xml
<sw:when test="r.amount &lt; 0"><span class="loss">Refund</span></sw:when>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-when)

<a id="sw-otherwise"></a>

## `<sw:otherwise>`

提供兜底文本。省略时，未命中任何条件就不输出。

**父级** [`sw:choose`](#sw-choose)

**子级** [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

XSD 接受 id 和 class，但该节点没有独立的样式解析。需要控制文字样式时请给外层 span 或单元格加类。

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-otherwise--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="sw-otherwise--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |

```xml
<sw:otherwise>Pending</sw:otherwise>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-otherwise)

<a id="a"></a>

## `<a>`

必须且只能指定一种地址。富文本标签需用 native。支持 HTTP(S)、mailto 及 #Sales!A1 等内部地址，最长 2,083 个字符。

**父级** [`sw:text`](#sw-text), [`th`](#th), [`td`](#td)

**子级** [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="a--id"></a>`id` | 可选 | `report` | 匹配 #report，建议使用可用于选择器的标识符。 |
| <a id="a--class"></a>`class` | 可选 | `money loss` | 空格分隔，.money 和 .loss 均可命中。 |
| <a id="a--href-template"></a>`href-template` | 三选一 | `https://example.org/{id}` | 路径值按 UTF-8 百分号编码。循环内用 {r.id}，明细列用 {id}。与其他地址写法互斥。 |
| <a id="a--type"></a>`type` | 可选 | `native` | 默认 formula 写 HYPERLINK，native 写原生链接并支持富文本。必须提供地址。 |
| <a id="a--href"></a>`href` | 三选一 | `#Sales!A1` | 固定地址。href、sw:href、href-template 三选一。 |
| <a id="a--sw-href"></a>`sw:href` | 三选一 | `order.url` | 当前作用域的地址路径。三种地址写法选一种。 |
| <a id="a--sw-value"></a>`sw:value` | 可选 | `r.name` | 链接显示文字的表达式，链接体留空。 |

```xml
<a sw:href="r.url" type="native">View <span class="em">order</span></a>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#a)

<a id="sw-conditional-format"></a>

## `<sw:conditional-format>`

按声明顺序应用差异颜色，先声明的规则优先。原样式与锁定状态不变。

**父级** [`sw:sheet`](#sw-sheet)

**子级** 无

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-conditional-format--range"></a>`range` | 必填 | `C2:D4` | 当前表的单格或矩形 A1 范围，不加美元符号。 |
| <a id="sw-conditional-format--formula"></a>`formula` | 必填 | `$B2="No"` | 可信 Excel 公式，以左上角为基准。`$B2` 随行变化，开头 `=` 可省略。兼顾两种格式时使用 XLSB 子集。 |
| <a id="sw-conditional-format--class"></a>`class` | 必填 | `disabled` | 独立 SCSS 类，只允许 background-color 和 color，至少一项。 |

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

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-conditional-format)

<a id="sw-validation"></a>

## `<sw:validation>`

直接输入不符合公式时显示停止提示。验证区域不能重叠，包括下拉框。粘贴和已有数据需在应用端复核。

**父级** [`sw:sheet`](#sw-sheet)

**子级** 无

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-validation--range"></a>`range` | 必填 | `D2:D4` | 当前表的单格或矩形 A1 范围，不加美元符号。 |
| <a id="sw-validation--formula"></a>`formula` | 必填 | `$B2="Yes"` | 可信 Excel 公式，以左上角为基准。`$B2` 随行变化，开头 `=` 可省略。兼顾两种格式时使用 XLSB 子集。 |
| <a id="sw-validation--allowblank"></a>`allowBlank` | 可选 | `false` | Excel 忽略空值，默认 false。 |
| <a id="sw-validation--errortitle"></a>`errorTitle` | 可选 | `Notes disabled` | 最长 32 个 UTF-16 代码单元，需同时提供 errorMessage。 |
| <a id="sw-validation--errormessage"></a>`errorMessage` | 可选 | `Select Yes first` | 1–225 个 UTF-16 代码单元。两项均省略时使用默认提示。 |

```xml
<sw:validation range="D2:D4" formula='$B2="Yes"' errorMessage="Select Yes first"/>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-validation)

<a id="sw-dropdown"></a>

## `<sw:dropdown>`

自动生成的选项表使用 `veryHidden`。内联选项不生成辅助表。引用已有区域时保留源表的可见性。

为固定区域添加列表验证，不写数据。行数不固定时用 sw:column 的 dropdown。

**父级** [`sw:sheet`](#sw-sheet)

**子级** 无

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-dropdown--range"></a>`range` | 必填 | `B2:B100` | 本表 A1 单格或从左上到右下的矩形，不加美元符号或工作表前缀。 |
| <a id="sw-dropdown--options"></a>`options` | 必填 | `statuses` | 返回 Dropdown、String[] 或非空字符串 Iterable 的表达式。列表项 1–32,767 个。 |
| <a id="sw-dropdown--enabledwhen"></a>`enabledWhen` | 可选 | `$B2="Yes"` | 以首格为基准的可信 Excel 公式。为假时引用 veryHidden 辅助表中的空白格，设置后关闭忽略空值。省略时沿用绑定配置。 |

```xml
<sw:dropdown range="C2:C100" options="owners" enabledWhen='$B2="Yes"'/>
```

箭头可能仍可见，已有值保留。LibreOffice 另存为 XLSX 时可能丢失联动下拉。

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-dropdown)

<a id="sw-ignore-error"></a>

## `<sw:ignore-error>`

隐藏 Excel 检查提示。两个属性必须成对出现，全部省略会忽略整张表的所有支持项。数值与计算结果不变。

**父级** [`sw:sheet`](#sw-sheet)

**子级** 无

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-ignore-error--range"></a>`range` | 成对 | `B2:B100` | 本表 A1 单格或从左上到右下的矩形，不加美元符号或工作表前缀。 |
| <a id="sw-ignore-error--type"></a>`type` | 成对 | `numberStoredAsText` | 下方九种检查名称之一。必须同时给出 range。 |

| `type` | 检查项 |
| --- | --- |
| `numberStoredAsText` | 数字存为文本 |
| `evalError` | 公式计算错误 |
| `twoDigitTextYear` | 两位数年份 |
| `formula` | 公式不一致 |
| `formulaRange` | 公式范围遗漏相邻单元格 |
| `unlockedFormula` | 公式未锁定 |
| `emptyCellReference` | 空单元格引用 |
| `listDataValidation` | 列表验证 |
| `calculatedColumn` | 计算列 |

```xml
<sw:ignore-error range="A2:A100" type="numberStoredAsText"/>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-ignore-error)

<a id="sw-component"></a>

## `<sw:component>`

独立注册的布局根元素。可选的 props 必须在最前。用 context.name 访问根绑定。组件样式局部生效。

**父级** 文档根节点

**子级** [`sw:props`](#sw-props), [`sw:text`](#sw-text), [`sw:spacer`](#sw-spacer), [`table`](#table), [`sw:details`](#sw-details), [`sw:horizontal`](#sw-horizontal), [`sw:slot`](#sw-slot), [`ui:*`](#ui-custom)

无属性。

```xml
<sw:component xmlns:sw="urn:sheetweave"><sw:slot/></sw:component>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-component)

<a id="sw-props"></a>

## `<sw:props>`

集中声明一次组件参数，同名参数不可重复。

**父级** [`sw:component`](#sw-component)

**子级** [`sw:prop`](#sw-prop)

无属性。

```xml
<sw:props><sw:prop name="title" required="true"/></sw:props>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-props)

<a id="sw-prop"></a>

## `<sw:prop>`

声明类型化参数。必填参数必须提供且不能为 null。可选参数无默认值时为 null。

**父级** [`sw:props`](#sw-props)

**子级** 无

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-prop--name"></a>`name` | 必填 | `title` | 参数标识符。保留名包括 context、xmlns、class、classLoader、true、false、null。 |
| <a id="sw-prop--type"></a>`type` | 可选 | `Integer` | 默认 String，可选 Integer、Boolean、LocalDate、Iterable、Object。日期用 ISO 格式，集合用动态绑定。 |
| <a id="sw-prop--required"></a>`required` | 可选 | `true` | 布尔值，默认 false。为 true 时禁止声明 default。 |
| <a id="sw-prop--default"></a>`default` | 可选 | `2` | 转换为所声明类型的字面量，仅限可选参数。 |

```xml
<sw:prop name="columns" type="Integer" default="2"/>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-prop)

<a id="sw-slot"></a>

## `<sw:slot>`

在组件内声明唯一插槽。未填充时不占行。调用方直接子块填入匿名插槽。

**父级** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**子级** 无

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-slot--name"></a>`name` | 可选 | `footer` | 可选标识符。省略表示默认插槽。 |

```xml
<sw:slot name="footer"/>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-slot)

<a id="sw-fill"></a>

## `<sw:fill>`

在 XML 组件调用中为命名插槽填充一次。内容使用调用方的数据和样式。

**父级** [`ui:*`](#ui-custom)

**子级** [`sw:text`](#sw-text), [`sw:spacer`](#sw-spacer), [`table`](#table), [`sw:details`](#sw-details), [`sw:horizontal`](#sw-horizontal), [`sw:slot`](#sw-slot), [`ui:*`](#ui-custom)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="sw-fill--name"></a>`name` | 必填 | `footer` | 必须对应一个已声明的命名插槽。 |

```xml
<sw:fill name="footer"><sw:text>Reviewed</sw:text></sw:fill>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#sw-fill)

<a id="ui-custom"></a>

## `<ui:*>`

将星号替换为 urn:components 下注册的名称。XML 组件接受声明的参数和插槽。Java 回调只接受可选 data 与条件，不接受子元素。用 componentSchema() 获取项目的具体名称。

**父级** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**子级** [`sw:text`](#sw-text), [`sw:spacer`](#sw-spacer), [`table`](#table), [`sw:details`](#sw-details), [`sw:horizontal`](#sw-horizontal), [`sw:slot`](#sw-slot), [`ui:*`](#ui-custom), [`sw:fill`](#sw-fill)

| 属性 | 要求 | 示例值 | 规则 |
| --- | --- | --- | --- |
| <a id="ui-custom--sw-if"></a>`sw:if` | 可选 | `!hidden` | 布尔值或比较式，默认显示。循环行按记录判断。 |
| <a id="ui-custom--data"></a>`data` | 可选 | `{orders}` | Java 回调输入。XML 组件仅在声明 data 时接受此属性。 |
| <a id="ui-custom--prop-name"></a>`prop-name` | 依声明 | `{title}` | 代表每个 XML 组件参数，需换为真实名称。传字面量或 {表达式}，必填性取决于 sw:prop。 |

```xml
<ui:Section xmlns:ui="urn:components" title="Sales"><sw:text>Orders</sw:text></ui:Section>
```

[↑ 标签](#tags) · [属性](#attributes) · [SCSS](#scss) · [English](Template-Reference.md#ui-custom)
