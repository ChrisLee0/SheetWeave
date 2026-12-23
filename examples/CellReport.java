import io.github.chrislee0.sheetweave.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Keep values typed. The formula includes a cached result for non-calculating readers. */
public final class CellReport {
    public static void main(String[] args) throws IOException {
        Map<String,String> grid = Collections.singletonMap("border-color", "#94A8BC");
        Map<String,String> heading = new HashMap<>(grid);
        heading.put("font-weight", "bold");
        SheetWeave.workbook(book -> {
            book.property("Source", "Orders");
            Sheet sheet = book.sheet("Invoice").hideGridLines().width(16, 28, 15, 12, 16, 32);
            sheet.styledRow(heading, "Order", "Created", "Price", "Discount", "Net", "Status");
            sheet.styledRow(grid, "000123",
                Cell.of(LocalDateTime.parse("2026-12-18T09:30:45.123")).dateFormat("yyyy-mm-dd hh:mm:ss.000"),
                Cell.of(new BigDecimal("1200.00")).numberFormat("#,##0.00"),
                Cell.of(0.125).numberFormat("0.00%"),
                Cell.formula("C2*(1-D2)", 1050).numberFormat("#,##0.00"),
                RichText.create().append("Payment ")
                    .append("overdue", f -> f.bold().color("#CC0000").fontSize(14))
                    .append(" (review)", f -> f.italic()));
            sheet.ignoreErrors("A2", IgnoredError.NUMBER_STORED_AS_TEXT);
        }).writeTo(Paths.get("target/cells.xlsx"));
    }
}
