import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class DropdownReport {
    public static void main(String[] args) throws IOException {
        Dropdown status = Dropdown.of("Pending", "Shipped", "Delivered")
            .shared().allowBlank(false).error("Invalid status", "Choose a status from the list.");
        Details<String> layout = Details.<String>create()
            .column("Order ID", 18, id -> id)
            .column("Status", 20, id -> "Pending").dropdown(status).unlocked();
        Files.createDirectories(Paths.get("target"));
        for (ExcelFormat format : ExcelFormat.values()) {
            Path path = Paths.get("target", "dropdown." + format.extension());
            try (OutputStream out = Files.newOutputStream(path);
                 WorkbookWriter book = format.writer(out)) {
                book.sheet("Orders").freezeTopRow().protect().autoFilter()
                    .blocks(layout.rows(Arrays.asList("ORD-001", "ORD-002", "ORD-003")));
                book.sheet("Entry").freezeTopRow()
                    .header(Header.of("Order ID", 18), Header.of("Status", 20), Header.of("Warehouse", 22))
                    .dropdownColumn("B", 2, status)
                    .dropdownColumn("C", 2, Dropdown.of("North", "South"))
                    .row("ORD-004", "Shipped", "North");
            }
        }
    }
}
