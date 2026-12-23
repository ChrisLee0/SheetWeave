import io.github.chrislee0.sheetweave.TemplateCache;
import java.math.BigDecimal;
import java.nio.file.Paths;
import java.util.*;

/** Run from repository root; see examples/README.md. */
public class SalesReport {
    private static final TemplateCache REPORT = TemplateCache.files(
        Paths.get("examples/sales/sales.sw.xml"), Paths.get("examples/sales/sales.scss"));

    public static void main(String[] args) throws Exception {
        List<Map<String, Object>> orders = new ArrayList<>();
        orders.add(order("客户 A", "12345.67"));
        orders.add(order("客户 B", "800.00"));
        REPORT.debug(Boolean.getBoolean("sheetweave.debug"));
        REPORT.render()
            .bind("orders", orders).bind("showNote", true).bind("note", "已复核")
            .writeTo(Paths.get("target/sales.xlsx"));
        System.out.println("Generated target/sales.xlsx");
    }
    private static Map<String, Object> order(String customer, String amount) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("customer", customer);
        row.put("amount", new BigDecimal(amount));
        row.put("visible", true);
        return row;
    }
}
