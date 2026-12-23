# SheetWeave · XML and SCSS reference

**English** · [简体中文](Template-Reference.zh-CN.md) · 0.1.0-SNAPSHOT · XLSX / XLSB

[Quick start](#start) · [Tags](#tags) · [Attributes](#attributes) · [Selectors](#selectors) · [SCSS properties](#scss) · [Bindings](#values) · [Components](#components)

Find a tag to see its full attribute table. If you only know an attribute, use the reverse index. Each tag links to its parents and children. Examples are fragments unless a root element is shown.

<a id="start"></a>

## Quick start

Save these UTF-8 files on the classpath. Declare sw as urn:sheetweave. Keep table, tr, th, td, span and a outside the sw namespace. Names are case-sensitive.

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

Keep one cache per layout. Bind rows to an Iterable of records with name, amount and visible. The .loss rule applies only if the class is explicitly present. The stylesheet file name is passed explicitly.

```java
private static final TemplateCache REPORT =
    TemplateCache.resources("orders.sw.xml", "orders.sw.scss");

public void export(Iterable<?> rows, java.nio.file.Path output) throws java.io.IOException {
    REPORT.render().bind("rows", rows).writeTo(output);
}
```

Use TemplateCache.files(xmlPath, scssPath) and debug(true) for live edits. clear() drops the cached plan. A new render keeps its bindings private.

<a id="tags"></a>

## XML tag index

| Element | Required attributes | Use |
| --- | --- | --- |
| [`sw:workbook`](#sw-workbook) | — | Start a workbook |
| [`sw:property`](#sw-property) | `name`, `value` | Store a custom string in the workbook metadata |
| [`sw:sheet`](#sw-sheet) | `name` | Create a worksheet |
| [`sw:text`](#sw-text) | — | Write a single row of text or a typed value |
| [`sw:spacer`](#sw-spacer) | — | Advance by empty rows |
| [`sw:horizontal`](#sw-horizontal) | — | Open one or more lanes side by side |
| [`sw:lane`](#sw-lane) | `columns` | Reserve a fixed number of columns |
| [`table`](#table) | — | Lay out rows and sections in document order |
| [`thead`](#thead) | — | Group header rows |
| [`tbody`](#tbody) | — | Group detail rows |
| [`tfoot`](#tfoot) | — | Group totals or notes |
| [`tr`](#tr) | — | Write one row or repeat over a non-null Iterable or array |
| [`th`](#th) | — | Header cell |
| [`td`](#td) | — | Data cell |
| [`sw:details`](#sw-details) | `data` | Generate one header row and one row per record from at least one column |
| [`sw:column`](#sw-column) | `header`, `field` | Define the heading and value together |
| [`span`](#span) | — | Create a rich text run |
| [`sw:out`](#sw-out) | `value` | Insert a value as text |
| [`sw:choose`](#sw-choose) | — | Try one or more when branches in order, then an optional final otherwise |
| [`sw:when`](#sw-when) | `test` | Emit mixed text on the first true condition |
| [`sw:otherwise`](#sw-otherwise) | — | Supply fallback text |
| [`a`](#a) | — | Use exactly one destination |
| [`sw:conditional-format`](#sw-conditional-format) | `range`, `formula`, `class` | Change colors when a formula is true |
| [`sw:validation`](#sw-validation) | `range`, `formula` | Reject invalid direct entry |
| [`sw:dropdown`](#sw-dropdown) | `range`, `options` | Apply list validation to a fixed rectangle without writing data |
| [`sw:ignore-error`](#sw-ignore-error) | — | Suppress Excel warnings |
| [`sw:component`](#sw-component) | — | Root of a separately registered layout |
| [`sw:props`](#sw-props) | — | Declare the component interface once |
| [`sw:prop`](#sw-prop) | `name` | Declare a typed parameter |
| [`sw:slot`](#sw-slot) | — | Reserve a unique insertion point inside a component |
| [`sw:fill`](#sw-fill) | `name` | Supply a named slot once on an XML component call |
| [`ui:*`](#ui-custom) | — | Replace * with a registered name in urn:components |

<a id="attributes"></a>

## Attribute index

Choose a tag in the right column to jump directly to its attribute row. The same name can have different meanings.

| Name | Available on |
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

## Bindings, conditions and units

Use paths such as r.owner.name for Map keys or public bean getters. A null leaf writes a blank. Missing keys and null intermediate objects fail. Values also include quoted strings, decimals, true, false and null.

Use a boolean, a leading ! or one comparison. Ordering requires numbers. Escape < as &lt; and & as &amp; in XML. Compute compound conditions and arithmetic before binding.

```text
==   !=   >   >=   <   <=
```

XML booleans accept true, false, 1 and 0. Identifiers start with an ASCII letter or underscore, followed by letters, digits or underscores. A1 ranges end at XFD1048576. Declare column widths before repeated rows. Conflicting widths for a physical column fail.

<a id="components"></a>

## Register a component

Save this definition in Section.sw.xml. The prop title belongs to the component. The footer resolves in the caller.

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

## SCSS selectors and precedence

| Selector | Meaning |
| --- | --- |
| `*` | Every style node |
| `sheet, text` | Local tag names without sw prefix |
| `.money` | Class |
| `#note` | ID |
| `td.money.loss` | Both classes on a td |
| `thead th` | Descendant, at any depth |
| `th, td` | Selector list |
| `.report { td { color: navy; } }` | Nested descendant |
| `td { &.loss { color: red; } }` | One leading & reuses the parent selector |

Inherit eligible properties first. Match rules by ID count, then class count, then tag count. Later ties win. XML cell attributes override the corresponding rules. Band colors overlay SCSS colors on body rows. An explicit backgroundColor wins over banding. Use span for individual font runs.

Use /* comments */ and semicolon-delimited declarations. No variables, imports, pseudo-classes, child combinators, attribute selectors, !important or XML style strings. Colors accept #RRGGBB, rgb(0, 128, 255) and opaque CSS names such as navy.

Use a standalone class for [conditional formatting](#sw-conditional-format). Its selector has no parent. Only `background-color` and `color` are supported.

<a id="scss"></a>

## SCSS properties

| Property | Inherited | Example | Values and behavior |
| --- | --- | --- | --- |
| <a id="css-font-family"></a>`font-family` | Yes | `Calibri` | One font name. Quote names containing spaces. Default Calibri. |
| <a id="css-font-size"></a>`font-size` | Yes | `12pt` | 1pt–409pt, whole points. Default 11pt. The pt suffix is required here. |
| <a id="css-font-weight"></a>`font-weight` | Yes | `bold` | normal (default) or bold. Numeric weights are unsupported. |
| <a id="css-font-style"></a>`font-style` | Yes | `italic` | normal (default) or italic. |
| <a id="css-color"></a>`color` | Yes | `navy` | Text color. Omit for workbook default. |
| <a id="css-background-color"></a>`background-color` | No | `#EAF3FF` | Solid fill. Omit for no fill. Apply directly to th or td. |
| <a id="css-text-align"></a>`text-align` | Yes | `right` | left, center or right. Omit for Excel’s general alignment. |
| <a id="css-vertical-align"></a>`vertical-align` | No | `middle` | top, middle or bottom. Use middle for centered SCSS text. Default bottom. |
| <a id="css-indent"></a>`indent` | No | `2` | 0–250 levels. Default 0. Avoid combining with centered text. |
| <a id="css-border-style"></a>`border-style` | No | `thin` | none, thin, medium, thick, dashed, dotted or double. No border unless a border property is set. |
| <a id="css-border-color"></a>`border-color` | No | `rgb(30, 90, 140)` | Defaults to black when a border is drawn. Setting only the color creates a thin border. |
| <a id="css--excel-number-format"></a>`-excel-number-format` | No | `"#,##0.00"` | Excel display code. Quote codes containing semicolons. Does not change value types. |
| <a id="css--excel-date-format"></a>`-excel-date-format` | No | `"yyyy-mm-dd"` | Alias of -excel-number-format. Both write the same key. Use typed dates. |
| <a id="css--excel-wrap-text"></a>`-excel-wrap-text` | No | `true` | true or false (default). Set row height separately for predictable wrapping. |
| <a id="css--excel-locked"></a>`-excel-locked` | No | `false` | true (default) or false. Only enforced when sheet protection is enabled. |

[Quick start](#start) · [Tags](#tags) · [Attributes](#attributes) · [Selectors](#selectors) · [SCSS properties](#scss) · [Bindings](#values) · [Components](#components)

<a id="sw-workbook"></a>

## `<sw:workbook>`

Start a workbook. Put all properties before the first sheet. Include at least one sheet.

**Parent** Document root

**Children** [`sw:property`](#sw-property), [`sw:sheet`](#sw-sheet)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-workbook--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="sw-workbook--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |

```xml
<sw:workbook xmlns:sw="urn:sheetweave"><sw:sheet name="Sales"/></sw:workbook>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-workbook)

<a id="sw-property"></a>

## `<sw:property>`

Store a custom string in the workbook metadata. Use a unique name.

**Parent** [`sw:workbook`](#sw-workbook)

**Children** None

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-property--name"></a>`name` | Required | `Source` | Nonblank, up to 255 characters. Identical spelling replaces a value. Case-only duplicates fail. |
| <a id="sw-property--value"></a>`value` | Required | `ERP` | Literal string, including an empty string. |

```xml
<sw:property name="Source" value="Orders"/>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-property)

<a id="sw-sheet"></a>

## `<sw:sheet>`

Create a worksheet. Blocks write from top to bottom in declaration order. Validation and error rules do not move the cursor.

**Parent** [`sw:workbook`](#sw-workbook)

**Children** [`sw:text`](#sw-text), [`sw:spacer`](#sw-spacer), [`table`](#table), [`sw:details`](#sw-details), [`sw:horizontal`](#sw-horizontal), [`sw:slot`](#sw-slot), [`ui:*`](#ui-custom), [`sw:conditional-format`](#sw-conditional-format), [`sw:validation`](#sw-validation), [`sw:dropdown`](#sw-dropdown), [`sw:ignore-error`](#sw-ignore-error)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-sheet--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="sw-sheet--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="sw-sheet--name"></a>`name` | Required | `Orders` | 1–31 characters, unique ignoring case. Exclude [ ] : * ? / and backslash. |
| <a id="sw-sheet--visibility"></a>`visibility` | Optional | `veryHidden` | visible (default), hidden or veryHidden. Keep at least one sheet visible. Only hidden tabs appear in Excel’s Unhide dialog. |
| <a id="sw-sheet--active"></a>`active` | Optional | `true` | Boolean, default false. Select at most one visible tab. Without a selection the first visible tab opens. |
| <a id="sw-sheet--used-range"></a>`used-range` | Optional | `A1:C51` | Exact generated bounds. Omit when the final size is unknown. |
| <a id="sw-sheet--widths"></a>`widths` | Optional | `20,14.5` | Comma-separated character widths, each above 0 through 254.29. Choose one width unit. |
| <a id="sw-sheet--widths-pixels"></a>`widths-pixels` | Optional | `145,89` | Comma-separated integer pixels including padding, 1–1785. Choose one width unit. |
| <a id="sw-sheet--widths-raw"></a>`widths-raw` | Optional | `21,12.5` | Comma-separated raw OOXML widths, each above 0 through 255. Choose one width unit. |
| <a id="sw-sheet--show-grid-lines"></a>`show-grid-lines` | Optional | `false` | Boolean, visible by default. Independent of borders. |
| <a id="sw-sheet--protect"></a>`protect` | Optional | `true` | Boolean, off by default. Protect the sheet without a password. Excludes protect-with. |
| <a id="sw-sheet--protect-with"></a>`protect-with` | Optional | `editKey` | Root binding name for a string password. Excludes protect. File encryption is separate. |
| <a id="sw-sheet--selectlockedcells"></a>`selectLockedCells` | Optional | `false` | Default true. False requires protect or protect-with and skips locked cells. Unlock input cells with `-excel-locked: false`. |
| <a id="sw-sheet--auto-filter"></a>`auto-filter` | Optional | `A3:D90` | true covers written rows. An A1 rectangle includes its header. Omit to disable. Excludes filter-header. |
| <a id="sw-sheet--filter-header"></a>`filter-header` | Optional | `3` | One-based header row, through the final written row. Excludes auto-filter. |
| <a id="sw-sheet--freeze-rows"></a>`freeze-rows` | Optional | `2` | Freeze the first 1–1,048,575 rows. Omit for none. |
| <a id="sw-sheet--freeze-cols"></a>`freeze-cols` | Optional | `1` | Freeze the first 1–16,383 columns. Omit for none. |

```xml
<sw:sheet name="Sales" active="true" widths="24,15" freeze-rows="1" auto-filter="true"><sw:text>Sales</sw:text></sw:sheet>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-sheet)

<a id="sw-text"></a>

## `<sw:text>`

Write a single row of text or a typed value. Choose a fixed or bound span. A link must occupy the whole cell.

**Parent** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**Children** [`a`](#a), [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-text--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="sw-text--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="sw-text--sw-if"></a>`sw:if` | Optional | `!hidden` | Boolean or comparison. Defaults to visible. On a repeating row, evaluated per item. |
| <a id="sw-text--format"></a>`format` | Optional | `#,##0.00` | Excel display code, e.g. yyyy-mm-dd. Overrides the stylesheet without converting strings to numbers. → [`-excel-number-format`](#css--excel-number-format) |
| <a id="sw-text--sw-value"></a>`sw:value` | Optional | `r.amount` | Typed expression. Leave content empty. A null leaf yields a blank cell. |
| <a id="sw-text--span"></a>`span` | Optional | `3` | Merge across 1–16,384 columns. Default 1. Excludes sw:span. |
| <a id="sw-text--sw-span"></a>`sw:span` | Optional | `columns` | Expression yielding a positive integer within the available width. Excludes span. |
| <a id="sw-text--height"></a>`height` | Optional | `24` | Row height in whole points, 1–409. Omit for sheet default. |

```xml
<sw:text span="2" height="26">Total: <sw:out value="total"/></sw:text>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-text)

<a id="sw-spacer"></a>

## `<sw:spacer>`

Advance by empty rows. A hidden spacer takes no space. No visible cell receives its style.

**Parent** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**Children** None

The schema accepts id and class here. This node has no independent style resolution. Apply a class to a surrounding span or cell for visible text.

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-spacer--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="sw-spacer--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="sw-spacer--sw-if"></a>`sw:if` | Optional | `!hidden` | Boolean or comparison. Defaults to visible. On a repeating row, evaluated per item. |
| <a id="sw-spacer--rows"></a>`rows` | Optional | `2` | 1–1,048,576 blank rows. Default 1. |

```xml
<sw:spacer rows="2" sw:if="showGap"/>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-spacer)

<a id="sw-horizontal"></a>

## `<sw:horizontal>`

Open one or more lanes side by side. The tallest lane determines the next block’s row. Keep total width including gaps within 16,384 columns.

**Parent** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**Children** [`sw:lane`](#sw-lane)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-horizontal--gap"></a>`gap` | Optional | `1` | Nonnegative integer count of empty columns between lanes. Default 0. |
| <a id="sw-horizontal--sw-if"></a>`sw:if` | Optional | `!hidden` | Boolean or comparison. Defaults to visible. On a repeating row, evaluated per item. |

```xml
<sw:horizontal gap="1"><sw:lane columns="2"><sw:text>Left</sw:text></sw:lane><sw:lane columns="1"><sw:text>Right</sw:text></sw:lane></sw:horizontal>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-horizontal)

<a id="sw-lane"></a>

## `<sw:lane>`

Reserve a fixed number of columns. Merges and child blocks must fit inside the lane.

**Parent** [`sw:horizontal`](#sw-horizontal)

**Children** [`sw:text`](#sw-text), [`sw:spacer`](#sw-spacer), [`table`](#table), [`sw:details`](#sw-details), [`sw:horizontal`](#sw-horizontal), [`sw:slot`](#sw-slot), [`ui:*`](#ui-custom)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-lane--columns"></a>`columns` | Required | `3` | Lane width in columns, 1–16,384. |

```xml
<sw:lane columns="2"><sw:text span="2">Team</sw:text></sw:lane>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-lane)

<a id="table"></a>

## `<table>`

Lay out rows and sections in document order. Alternating colors apply to td cells in tbody and rows directly under table. Use a section when banding rows.

**Parent** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**Children** [`thead`](#thead), [`tbody`](#tbody), [`tfoot`](#tfoot), [`tr`](#tr)

Direct tr children also participate in banding. Header and footer sections do not.

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="table--odd-background"></a>`odd-background` | Optional | `#EAF3FF` | Background for odd visible body rows. The first visible row is odd. |
| <a id="table--even-background"></a>`even-background` | Optional | `#EAF3FF` | Background for even visible body rows. The first visible row is odd. |
| <a id="table--odd-color"></a>`odd-color` | Optional | `navy` | Text color for odd visible body rows. The first visible row is odd. |
| <a id="table--even-color"></a>`even-color` | Optional | `navy` | Text color for even visible body rows. The first visible row is odd. |
| <a id="table--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="table--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="table--sw-if"></a>`sw:if` | Optional | `!hidden` | Boolean or comparison. Defaults to visible. On a repeating row, evaluated per item. |

```xml
<table odd-background="#EAF3FF"><tbody><tr><td>North</td></tr></tbody></table>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#table)

<a id="thead"></a>

## `<thead>`

Group header rows. Hiding the group hides all of its rows. Use sheet settings for freezing.

**Parent** [`table`](#table)

**Children** [`tr`](#tr)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="thead--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="thead--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="thead--sw-if"></a>`sw:if` | Optional | `!hidden` | Boolean or comparison. Defaults to visible. On a repeating row, evaluated per item. |

```xml
<thead><tr><th>Team</th></tr></thead>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#thead)

<a id="tbody"></a>

## `<tbody>`

Group detail rows. Banding starts with the first visible body row.

**Parent** [`table`](#table)

**Children** [`tr`](#tr)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="tbody--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="tbody--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="tbody--sw-if"></a>`sw:if` | Optional | `!hidden` | Boolean or comparison. Defaults to visible. On a repeating row, evaluated per item. |

```xml
<tbody><tr sw:each="r : rows"><td sw:value="r.name"/></tr></tbody>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#tbody)

<a id="tfoot"></a>

## `<tfoot>`

Group totals or notes. Bind precomputed values or formulas supplied by Java.

**Parent** [`table`](#table)

**Children** [`tr`](#tr)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="tfoot--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="tfoot--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="tfoot--sw-if"></a>`sw:if` | Optional | `!hidden` | Boolean or comparison. Defaults to visible. On a repeating row, evaluated per item. |

```xml
<tfoot><tr><td sw:value="total"/></tr></tfoot>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#tfoot)

<a id="tr"></a>

## `<tr>`

Write one row or repeat over a non-null Iterable or array. Each item gets its index before filtering. Leave cells out where an earlier rowspan occupies columns.

**Parent** [`table`](#table), [`thead`](#thead), [`tbody`](#tbody), [`tfoot`](#tfoot)

**Children** [`th`](#th), [`td`](#td)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="tr--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="tr--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="tr--sw-if"></a>`sw:if` | Optional | `!hidden` | Boolean or comparison. Defaults to visible. On a repeating row, evaluated per item. |
| <a id="tr--height"></a>`height` | Optional | `24` | Row height in whole points, 1–409. Omit for sheet default. |
| <a id="tr--sw-each"></a>`sw:each` | Optional | `r : rows` | Alias, colon and source expression. Empty input emits no rows. |
| <a id="tr--sw-index"></a>`sw:index` | Optional | `i` | Loop-only alias distinct from the item. i.index starts at 0, i.number at 1. i.first and i.even are booleans. |

```xml
<tr sw:each="r : rows" sw:index="i" sw:if="r.visible"><td sw:value="i.number"/><td sw:value="r.name"/></tr>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#tr)

<a id="th"></a>

## `<th>`

Header cell. Accepts all td attributes plus a choice of three width units. Use SCSS or attributes for emphasis.

**Parent** [`tr`](#tr)

**Children** [`a`](#a), [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="th--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="th--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="th--format"></a>`format` | Optional | `#,##0.00` | Excel display code, e.g. yyyy-mm-dd. Overrides the stylesheet without converting strings to numbers. → [`-excel-number-format`](#css--excel-number-format) |
| <a id="th--sw-value"></a>`sw:value` | Optional | `r.amount` | Typed expression. Leave content empty. A null leaf yields a blank cell. |
| <a id="th--textalign"></a>`textAlign` | Optional | `center` | left, center or right. Overrides text-align. → [`text-align`](#css-text-align) |
| <a id="th--verticalalign"></a>`verticalAlign` | Optional | `center` | top, center, middle or bottom. Both center and middle center vertically. → [`vertical-align`](#css-vertical-align) |
| <a id="th--backgroundcolor"></a>`backgroundColor` | Optional | `#EAF3FF` | Opaque color. Overrides SCSS and row banding. → [`background-color`](#css-background-color) |
| <a id="th--bold"></a>`bold` | Optional | `true` | Boolean. false cancels inherited bold. → [`font-weight`](#css-font-weight) |
| <a id="th--italic"></a>`italic` | Optional | `false` | Boolean. false cancels inherited italics. → [`font-style`](#css-font-style) |
| <a id="th--fontsize"></a>`fontSize` | Optional | `14` | Whole points from 1 to 409, with optional pt suffix. → [`font-size`](#css-font-size) |
| <a id="th--indent"></a>`indent` | Optional | `2` | Excel indentation level 0–250. Prefer left or right alignment. → [`indent`](#css-indent) |
| <a id="th--rowspan"></a>`rowspan` | Optional | `2` | 1–1,048,576 rows including the current row. Default 1. |
| <a id="th--colspan"></a>`colspan` | Optional | `3` | 1–16,384 columns including the current cell. Default 1. |
| <a id="th--width"></a>`width` | Optional | `18.5` | Display characters, above 0 through 254.29. Choose one unit. A merged header applies this width to each covered column. |
| <a id="th--width-pixels"></a>`width-pixels` | Optional | `145` | Integer pixels, 1–1785. Excludes width and width-raw. |
| <a id="th--width-raw"></a>`width-raw` | Optional | `20` | Raw OOXML width above 0 through 255. Excludes width and width-pixels. |

```xml
<th width="22" textAlign="center" verticalAlign="center" bold="true">Team</th>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#th)

<a id="td"></a>

## `<td>`

Data cell. Choose a typed binding, mixed text or one link. Keep a cell in the row even when the displayed value is conditional.

**Parent** [`tr`](#tr)

**Children** [`a`](#a), [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="td--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="td--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="td--format"></a>`format` | Optional | `#,##0.00` | Excel display code, e.g. yyyy-mm-dd. Overrides the stylesheet without converting strings to numbers. → [`-excel-number-format`](#css--excel-number-format) |
| <a id="td--sw-value"></a>`sw:value` | Optional | `r.amount` | Typed expression. Leave content empty. A null leaf yields a blank cell. |
| <a id="td--textalign"></a>`textAlign` | Optional | `center` | left, center or right. Overrides text-align. → [`text-align`](#css-text-align) |
| <a id="td--verticalalign"></a>`verticalAlign` | Optional | `center` | top, center, middle or bottom. Both center and middle center vertically. → [`vertical-align`](#css-vertical-align) |
| <a id="td--backgroundcolor"></a>`backgroundColor` | Optional | `#EAF3FF` | Opaque color. Overrides SCSS and row banding. → [`background-color`](#css-background-color) |
| <a id="td--bold"></a>`bold` | Optional | `true` | Boolean. false cancels inherited bold. → [`font-weight`](#css-font-weight) |
| <a id="td--italic"></a>`italic` | Optional | `false` | Boolean. false cancels inherited italics. → [`font-style`](#css-font-style) |
| <a id="td--fontsize"></a>`fontSize` | Optional | `14` | Whole points from 1 to 409, with optional pt suffix. → [`font-size`](#css-font-size) |
| <a id="td--indent"></a>`indent` | Optional | `2` | Excel indentation level 0–250. Prefer left or right alignment. → [`indent`](#css-indent) |
| <a id="td--rowspan"></a>`rowspan` | Optional | `2` | 1–1,048,576 rows including the current row. Default 1. |
| <a id="td--colspan"></a>`colspan` | Optional | `3` | 1–16,384 columns including the current cell. Default 1. |

```xml
<td textAlign="right" indent="1" format="#,##0.00" sw:value="r.amount"/>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#td)

<a id="sw-details"></a>

## `<sw:details>`

Generate one header row and one row per record from at least one column. Select the generated table, thead th and tbody td in SCSS. Use Java paging for oversized exports.

**Parent** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**Children** [`sw:column`](#sw-column)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-details--data"></a>`data` | Required | `orders` | Bound Iterable or array. Supply a fresh source per render. |
| <a id="sw-details--header-height"></a>`header-height` | Optional | `26` | Header height in whole points, 1–409. |
| <a id="sw-details--row-height"></a>`row-height` | Optional | `19` | Body height in whole points, 1–409. |
| <a id="sw-details--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="sw-details--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="sw-details--sw-if"></a>`sw:if` | Optional | `!hidden` | Boolean or comparison. Defaults to visible. On a repeating row, evaluated per item. |
| <a id="sw-details--odd-background"></a>`odd-background` | Optional | `#EAF3FF` | Background for odd visible body rows. The first visible row is odd. |
| <a id="sw-details--even-background"></a>`even-background` | Optional | `#EAF3FF` | Background for even visible body rows. The first visible row is odd. |
| <a id="sw-details--odd-color"></a>`odd-color` | Optional | `navy` | Text color for odd visible body rows. The first visible row is odd. |
| <a id="sw-details--even-color"></a>`even-color` | Optional | `navy` | Text color for even visible body rows. The first visible row is odd. |

```xml
<sw:details data="rows" row-height="20"><sw:column header="Team" field="name"/></sw:details>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-details)

<a id="sw-column"></a>

## `<sw:column>`

Define the heading and value together. Column order follows the XML. Use row-relative paths without a loop alias.

**Parent** [`sw:details`](#sw-details)

**Children** None

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-column--header"></a>`header` | Required | `Amount` | Literal header text, not a path. |
| <a id="sw-column--dropdown"></a>`dropdown` | Optional | `statuses` | Expression for a Dropdown, String[] or Iterable of strings. Applies to data rows only. |
| <a id="sw-column--field"></a>`field` | Required | `owner.name` | Path on one record. For links this supplies the label. |
| <a id="sw-column--href"></a>`href` | Optional | `owner.url` | Destination field on the record. Excludes href-template. |
| <a id="sw-column--href-template"></a>`href-template` | Optional | `https://example.org/{id}` | Substitute UTF-8 percent-encoded paths. Use {r.id} in a loop and {id} on a column. Excludes other destinations. |
| <a id="sw-column--type"></a>`type` | Optional | `native` | formula (default) writes HYPERLINK. native writes a real link and supports rich text. Requires a destination. |
| <a id="sw-column--width"></a>`width` | Optional | `18.5` | Display characters, above 0 through 254.29. Choose one unit. A merged header applies this width to each covered column. |
| <a id="sw-column--width-pixels"></a>`width-pixels` | Optional | `145` | Integer pixels, 1–1785. Excludes width and width-raw. |
| <a id="sw-column--width-raw"></a>`width-raw` | Optional | `20` | Raw OOXML width above 0 through 255. Excludes width and width-pixels. |
| <a id="sw-column--class"></a>`class` | Optional | `money` | Space-separated classes for generated td cells. |
| <a id="sw-column--header-class"></a>`header-class` | Optional | `heading` | Space-separated classes for the generated th. |
| <a id="sw-column--format"></a>`format` | Optional | `#,##0.00` | Excel display code, e.g. yyyy-mm-dd. Overrides the stylesheet without converting strings to numbers. → [`-excel-number-format`](#css--excel-number-format) |
| <a id="sw-column--align"></a>`align` | Optional | `right` | Body cells only. left, center or right. Overrides text-align. → [`text-align`](#css-text-align) |

```xml
<sw:column header="Owner" field="owner.name" href="owner.url" width="22"/>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-column)

<a id="span"></a>

## `<span>`

Create a rich text run. Nest spans to override inherited font properties. Set backgrounds, borders and alignment on the enclosing cell.

**Parent** [`sw:text`](#sw-text), [`a`](#a), [`th`](#th), [`td`](#td), [`span`](#span), [`sw:when`](#sw-when), [`sw:otherwise`](#sw-otherwise)

**Children** [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="span--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="span--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |

```xml
<span class="warning">Due <sw:out value="date"/></span>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#span)

<a id="sw-out"></a>

## `<sw:out>`

Insert a value as text. Null contributes no characters. Wrap it in a span to style just this part.

**Parent** [`sw:text`](#sw-text), [`a`](#a), [`th`](#th), [`td`](#td), [`span`](#span), [`sw:when`](#sw-when), [`sw:otherwise`](#sw-otherwise)

**Children** None

The schema accepts id and class here. This node has no independent style resolution. Apply a class to a surrounding span or cell for visible text.

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-out--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="sw-out--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="sw-out--value"></a>`value` | Required | `r.name` | Expression converted to text, unlike typed sw:value. |

```xml
<sw:out value="order.name"/>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-out)

<a id="sw-choose"></a>

## `<sw:choose>`

Try one or more when branches in order, then an optional final otherwise. Only the selected branch reads its values.

**Parent** [`sw:text`](#sw-text), [`a`](#a), [`th`](#th), [`td`](#td), [`span`](#span), [`sw:when`](#sw-when), [`sw:otherwise`](#sw-otherwise)

**Children** [`sw:when`](#sw-when), [`sw:otherwise`](#sw-otherwise)

The schema accepts id and class here. This node has no independent style resolution. Apply a class to a surrounding span or cell for visible text.

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-choose--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="sw-choose--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |

```xml
<sw:choose><sw:when test="paid">Paid</sw:when><sw:otherwise>Due</sw:otherwise></sw:choose>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-choose)

<a id="sw-when"></a>

## `<sw:when>`

Emit mixed text on the first true condition. Escape less-than signs in XML.

**Parent** [`sw:choose`](#sw-choose)

**Children** [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

The schema accepts id and class here. This node has no independent style resolution. Apply a class to a surrounding span or cell for visible text.

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-when--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="sw-when--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="sw-when--test"></a>`test` | Required | `r.amount >= 100` | Boolean or single comparison. The first true branch wins. |

```xml
<sw:when test="r.amount &lt; 0"><span class="loss">Refund</span></sw:when>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-when)

<a id="sw-otherwise"></a>

## `<sw:otherwise>`

Supply fallback text. Without a fallback an unmatched choice emits nothing.

**Parent** [`sw:choose`](#sw-choose)

**Children** [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

The schema accepts id and class here. This node has no independent style resolution. Apply a class to a surrounding span or cell for visible text.

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-otherwise--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="sw-otherwise--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |

```xml
<sw:otherwise>Pending</sw:otherwise>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-otherwise)

<a id="a"></a>

## `<a>`

Use exactly one destination. Use native for a rich label. Supported targets include HTTP(S), mailto and internal references such as #Sales!A1. Maximum length is 2,083 characters.

**Parent** [`sw:text`](#sw-text), [`th`](#th), [`td`](#td)

**Children** [`span`](#span), [`sw:out`](#sw-out), [`sw:choose`](#sw-choose)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="a--id"></a>`id` | Optional | `report` | Match #report. Use a selector-safe identifier. |
| <a id="a--class"></a>`class` | Optional | `money loss` | Space-separated classes. Both .money and .loss match. |
| <a id="a--href-template"></a>`href-template` | One of 3 | `https://example.org/{id}` | Substitute UTF-8 percent-encoded paths. Use {r.id} in a loop and {id} on a column. Excludes other destinations. |
| <a id="a--type"></a>`type` | Optional | `native` | formula (default) writes HYPERLINK. native writes a real link and supports rich text. Requires a destination. |
| <a id="a--href"></a>`href` | One of 3 | `#Sales!A1` | Fixed destination. Choose one of href, sw:href and href-template. |
| <a id="a--sw-href"></a>`sw:href` | One of 3 | `order.url` | Bound path in the current scope. Choose one destination. |
| <a id="a--sw-value"></a>`sw:value` | Optional | `r.name` | Expression for the label. Leave link content empty. |

```xml
<a sw:href="r.url" type="native">View <span class="em">order</span></a>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#a)

<a id="sw-conditional-format"></a>

## `<sw:conditional-format>`

Apply differential colors in declaration order. Earlier rules have higher priority. The underlying style and locking state stay unchanged.

**Parent** [`sw:sheet`](#sw-sheet)

**Children** None

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-conditional-format--range"></a>`range` | Required | `C2:D4` | One local A1 cell or rectangle, without dollar signs. |
| <a id="sw-conditional-format--formula"></a>`formula` | Required | `$B2="No"` | Trusted Excel formula relative to the top left. `$B2` follows each row. Optional leading `=`. Use the XLSB subset for both formats. |
| <a id="sw-conditional-format--class"></a>`class` | Required | `disabled` | Standalone SCSS class with only background-color and/or color. |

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

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-conditional-format)

<a id="sw-validation"></a>

## `<sw:validation>`

Excel shows a Stop alert when direct entry fails the formula. Keep validation targets disjoint, including dropdowns. Recheck pasted or existing values in the application.

**Parent** [`sw:sheet`](#sw-sheet)

**Children** None

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-validation--range"></a>`range` | Required | `D2:D4` | One local A1 cell or rectangle, without dollar signs. |
| <a id="sw-validation--formula"></a>`formula` | Required | `$B2="Yes"` | Trusted Excel formula relative to the top left. `$B2` follows each row. Optional leading `=`. Use the XLSB subset for both formats. |
| <a id="sw-validation--allowblank"></a>`allowBlank` | Optional | `false` | Excel Ignore blank flag, default false. |
| <a id="sw-validation--errortitle"></a>`errorTitle` | Optional | `Notes disabled` | Up to 32 UTF-16 units. Requires errorMessage. |
| <a id="sw-validation--errormessage"></a>`errorMessage` | Optional | `Select Yes first` | 1–225 UTF-16 units. Omit both fields for the default alert. |

```xml
<sw:validation range="D2:D4" formula='$B2="Yes"' errorMessage="Select Yes first"/>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-validation)

<a id="sw-dropdown"></a>

## `<sw:dropdown>`

Generated option sheets use `veryHidden`. Inline options need no helper sheet. A range reference preserves the user-defined visibility of its source sheet.

Apply list validation to a fixed rectangle without writing data. For a variable row count use sw:column dropdown.

**Parent** [`sw:sheet`](#sw-sheet)

**Children** None

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-dropdown--range"></a>`range` | Required | `B2:B100` | A1 cell or ordered rectangle on this sheet. Use neither dollar signs nor sheet prefixes. |
| <a id="sw-dropdown--options"></a>`options` | Required | `statuses` | Expression returning a Dropdown, String[] or Iterable of nonempty strings. Use 1–32,767 list items. |
| <a id="sw-dropdown--enabledwhen"></a>`enabledWhen` | Optional | `$B2="Yes"` | Trusted Excel formula anchored at the first cell. False selects a blank source on the veryHidden helper. Disables Ignore blank. Omitting it keeps the bound list settings. |

```xml
<sw:dropdown range="C2:C100" options="owners" enabledWhen='$B2="Yes"'/>
```

The arrow may remain visible. Existing values survive. LibreOffice may drop dependent lists when saving back to XLSX.

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-dropdown)

<a id="sw-ignore-error"></a>

## `<sw:ignore-error>`

Suppress Excel warnings. Supply both attributes or omit both for all supported checks across the sheet. Cell values and calculations stay unchanged.

**Parent** [`sw:sheet`](#sw-sheet)

**Children** None

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-ignore-error--range"></a>`range` | Paired | `B2:B100` | A1 cell or ordered rectangle on this sheet. Use neither dollar signs nor sheet prefixes. |
| <a id="sw-ignore-error--type"></a>`type` | Paired | `numberStoredAsText` | One of the nine check names below. Requires range. |

| `type` | Check |
| --- | --- |
| `numberStoredAsText` | Number stored as text |
| `evalError` | Formula evaluation |
| `twoDigitTextYear` | Two-digit year |
| `formula` | Inconsistent formula |
| `formulaRange` | Formula omits adjacent cells |
| `unlockedFormula` | Unlocked formula |
| `emptyCellReference` | Empty cell reference |
| `listDataValidation` | List validation |
| `calculatedColumn` | Calculated column |

```xml
<sw:ignore-error range="A2:A100" type="numberStoredAsText"/>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-ignore-error)

<a id="sw-component"></a>

## `<sw:component>`

Root of a separately registered layout. Put the optional props block first. Access root bindings through context.name. Component styles are local.

**Parent** Document root

**Children** [`sw:props`](#sw-props), [`sw:text`](#sw-text), [`sw:spacer`](#sw-spacer), [`table`](#table), [`sw:details`](#sw-details), [`sw:horizontal`](#sw-horizontal), [`sw:slot`](#sw-slot), [`ui:*`](#ui-custom)

No attributes.

```xml
<sw:component xmlns:sw="urn:sheetweave"><sw:slot/></sw:component>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-component)

<a id="sw-props"></a>

## `<sw:props>`

Declare the component interface once. Each prop name must be unique.

**Parent** [`sw:component`](#sw-component)

**Children** [`sw:prop`](#sw-prop)

No attributes.

```xml
<sw:props><sw:prop name="title" required="true"/></sw:props>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-props)

<a id="sw-prop"></a>

## `<sw:prop>`

Declare a typed parameter. Required props must be present and non-null. Optional props without a default resolve to null.

**Parent** [`sw:props`](#sw-props)

**Children** None

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-prop--name"></a>`name` | Required | `title` | Identifier. Reserved names include context, xmlns, class, classLoader, true, false and null. |
| <a id="sw-prop--type"></a>`type` | Optional | `Integer` | String (default), Integer, Boolean, LocalDate, Iterable or Object. Use ISO dates and bind collections dynamically. |
| <a id="sw-prop--required"></a>`required` | Optional | `true` | Boolean, default false. When true, omit default. |
| <a id="sw-prop--default"></a>`default` | Optional | `2` | Literal converted to the declared type. Optional props only. |

```xml
<sw:prop name="columns" type="Integer" default="2"/>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-prop)

<a id="sw-slot"></a>

## `<sw:slot>`

Reserve a unique insertion point inside a component. An unfilled slot emits no rows. Direct child blocks populate the unnamed slot.

**Parent** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**Children** None

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-slot--name"></a>`name` | Optional | `footer` | Optional identifier. Omit for the default slot. |

```xml
<sw:slot name="footer"/>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-slot)

<a id="sw-fill"></a>

## `<sw:fill>`

Supply a named slot once on an XML component call. Its contents use the caller’s bindings and stylesheet.

**Parent** [`ui:*`](#ui-custom)

**Children** [`sw:text`](#sw-text), [`sw:spacer`](#sw-spacer), [`table`](#table), [`sw:details`](#sw-details), [`sw:horizontal`](#sw-horizontal), [`sw:slot`](#sw-slot), [`ui:*`](#ui-custom)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="sw-fill--name"></a>`name` | Required | `footer` | Must match a declared named slot. |

```xml
<sw:fill name="footer"><sw:text>Reviewed</sw:text></sw:fill>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#sw-fill)

<a id="ui-custom"></a>

## `<ui:*>`

Replace * with a registered name in urn:components. XML calls accept declared props and slots. Java callbacks accept optional data and no children. Use componentSchema() for the exact project-specific names.

**Parent** [`sw:sheet`](#sw-sheet), [`sw:lane`](#sw-lane), [`sw:fill`](#sw-fill), [`sw:component`](#sw-component), [`ui:*`](#ui-custom)

**Children** [`sw:text`](#sw-text), [`sw:spacer`](#sw-spacer), [`table`](#table), [`sw:details`](#sw-details), [`sw:horizontal`](#sw-horizontal), [`sw:slot`](#sw-slot), [`ui:*`](#ui-custom), [`sw:fill`](#sw-fill)

| Attribute | Presence | Example value | Rules |
| --- | --- | --- | --- |
| <a id="ui-custom--sw-if"></a>`sw:if` | Optional | `!hidden` | Boolean or comparison. Defaults to visible. On a repeating row, evaluated per item. |
| <a id="ui-custom--data"></a>`data` | Optional | `{orders}` | Java callback input. XML components accept data only when declared. |
| <a id="ui-custom--prop-name"></a>`prop-name` | Per prop | `{title}` | Placeholder for each XML component prop. Use its actual name. Pass a literal or {expression}. Requiredness follows sw:prop. |

```xml
<ui:Section xmlns:ui="urn:components" title="Sales"><sw:text>Orders</sw:text></ui:Section>
```

[↑ Tags](#tags) · [Attributes](#attributes) · [SCSS](#scss) · [中文](Template-Reference.zh-CN.md#ui-custom)
