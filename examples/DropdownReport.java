import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class DropdownReport {
    public static void main(String[] args) throws IOException {
        Map<String,String> grid = Collections.singletonMap("border-color", "#94A8BC");
        Map<String,String> heading = new HashMap<>(grid);
        heading.put("font-weight", "bold");
        Dropdown status = Dropdown.of("Pending", "Shipped", "Delivered")
            .shared().allowBlank(false).error("Invalid status", "Choose a status from the list.");
        Details<String> layout = Details.<String>create()
            .column("Order ID", 18, id -> id)
            .column("Status", 20, id -> "Pending").dropdown(status).unlocked()
            .borders("#94A8BC");
        for (ExcelFormat format : ExcelFormat.values()) {
            Path path = Paths.get("target", "dropdown." + format.extension());
            SheetWeave.workbook(book -> {
                book.sheet("Orders").freezeTopRow().protect().autoFilter()
                    .details(layout, Arrays.asList("ORD-001", "ORD-002", "ORD-003"));
                book.sheet("Entry").freezeTopRow()
                    .header(heading, Header.of("Order ID", 18), Header.of("Status", 20), Header.of("Warehouse", 22))
                    .dropdownColumn("B", 2, status)
                    .dropdownColumn("C", 2, Dropdown.of("North", "South"))
                    .styledRow(grid, "ORD-004", "Shipped", "North");
            }).writeTo(path);
        }
    }
}
