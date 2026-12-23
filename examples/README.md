# Choose a workbook example

Run from the repository root with JDK 8+ and Maven. The final classpath entry exposes XML and SCSS resources. On Windows, separate classpath entries with `;`.

```sh
mvn clean verify
mkdir -p target/examples
javac -encoding UTF-8 -cp target/classes -d target/examples examples/*.java
export CLASSPATH=target/examples:target/classes:examples
java SalesReport
```

Replace `SalesReport` with the class for your use case. All output goes under `target/`.

| Use case | Example | What to check |
|---|---|---|
| Turn a list into a table | [QuickStart](QuickStart.java) | Typed columns and tracking links in `orders.xlsx` |
| Format individual cells | [CellReport](CellReport.java) | `cells.xlsx` has a typed timestamp, percentage, net amount formula and rich payment status |
| Style an XML table | [SalesReport](SalesReport.java) | [Merged headers and cell overrides](sales/sales.sw.xml), [shared styles](sales/sales.scss) and a reusable template in `sales.xlsx` |
| Build links from ordinary fields | [XmlLinkReport](XmlLinkReport.java) | [Internal navigation, rich native links and URL encoding](links/Report.sw.xml) in `xml-links.xlsx` and `xml-links.xlsb` |
| Reuse components side by side | [ComponentReport](ComponentReport.java) | [Unequal lists and slots](components/Report.sw.xml), Java footer, generated editor schemas in `schema/` |
| Group and export orders | [DeliveryReport](DeliveryReport.java) | [Summary](delivery/Summary.sw.xml) and [declarative detail columns](delivery/Details.sw.xml) share [one stylesheet](delivery/Report.scss). Default totals are 54 on time and 18 delayed |
| Combine XML and Java | [HybridReport](HybridReport.java) | [Cover](hybrid/Summary.sw.xml) followed by 2, 2 and 1 detail rows on separate sheets |
| Stream a large cursor | [StreamingReport](StreamingReport.java) | `large.xlsx` or `large.xlsb` repeats the header on each page and appends a count |
| Validate user input | [DropdownReport](DropdownReport.java) | Opens on Entry. Warehouses is hidden. The generated status list is veryHidden. Orders allows edits to status cells |
| Link inputs by row | [RulesReport](RulesReport.java) | [XML rules](rules/Report.sw.xml) and [SCSS](rules/Report.scss) produce `rules.xlsx` and `rules.xlsb` |
| Encrypt and protect a workbook | [ProtectedReport](ProtectedReport.java) | Set distinct disposable `SHEETWEAVE_OPEN` and `SHEETWEAVE_EDIT` environment variables. Open the file, filter Warehouse, then unlock a cell |

## Try the linked fields

Run `java RulesReport`. Open either output in Excel. Row 3 starts with No. C3 and D3 are gray, the owner list has no names and typing notes triggers a Stop alert. Change B3 to Yes, select an owner and enter notes. Switch back to No. The existing values remain, and rows 2 and 4 stay independent.

The header and task column are locked and cannot be selected. The input cells remain selectable even when gray. See [linked fields](../README.md#rules) for Java calls and client limitations.

## Edit a template without restarting

Keep the `TemplateCache` in [SalesReport](SalesReport.java) for the lifetime of the service.
Use `REPORT.debug(true)` while editing the two files. Each `REPORT.render()` then reloads both files.
The example reads this setting from `-Dsheetweave.debug=true`. To discard just one plan, call
`REPORT.clear()`. Run the example from the repository root so the relative paths resolve.

## Check page boundaries with a small heap

```sh
java -Xmx32m StreamingReport XLSX 1000001
java -Xmx32m StreamingReport XLSB 1000001
```

The first page ends with ID 999999 and the next begins with 1000000. See [benchmarks](../benchmarks/README.md) for larger runs.
For a database-backed [delivery report](DeliveryReport.java), query the grouped counts before opening the detail cursor.
Use the same snapshot, filters and counting unit. Keep the cursor and transaction open until writing finishes.
The caller closes the cursor and destination. For more than 1,048,575 detail rows use the hybrid pattern.
