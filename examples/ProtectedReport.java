import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.nio.file.*;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Run with SHEETWEAVE_OPEN and SHEETWEAVE_EDIT supplied by the environment. */
public final class ProtectedReport {
    public static void main(String[] args) throws IOException {
        Map<String,String> grid = Collections.singletonMap("border-color", "#94A8BC");
        Map<String,String> heading = new HashMap<>(grid);
        heading.put("font-weight", "bold");
        ExcelFormat format=ExcelFormat.valueOf(args.length==0 ? "XLSX" : args[0]);
        String open=System.getenv("SHEETWEAVE_OPEN"), edit=System.getenv("SHEETWEAVE_EDIT");
        if (open==null || open.isEmpty() || edit==null || edit.isEmpty())
            throw new IllegalArgumentException("Set SHEETWEAVE_OPEN and SHEETWEAVE_EDIT first");
        SheetWeave.workbook(book -> book.sheet("Orders").freezeTopRow().protect(edit).autoFilter()
            .header(heading, Header.of("Order",16), Header.of("Warehouse",24))
            .styledRow(grid, "ORD-001","North")
            .styledRow(grid, "ORD-002","South")
            .styledRow(grid, "ORD-003","North"))
            .encrypt(open).writeTo(Paths.get("target", "protected." + format.extension()));
    }
}
