import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.nio.file.*;

/** Run with SHEETWEAVE_OPEN and SHEETWEAVE_EDIT supplied by the environment. */
public final class ProtectedReport {
    public static void main(String[] args) throws IOException {
        ExcelFormat format=ExcelFormat.valueOf(args.length==0 ? "XLSX" : args[0]);
        String open=System.getenv("SHEETWEAVE_OPEN"), edit=System.getenv("SHEETWEAVE_EDIT");
        if (open==null || open.isEmpty() || edit==null || edit.isEmpty())
            throw new IllegalArgumentException("Set SHEETWEAVE_OPEN and SHEETWEAVE_EDIT first");
        Files.createDirectories(Paths.get("target"));
        try (OutputStream out=Files.newOutputStream(Paths.get("target","protected."+format.extension()))) {
            format.writeEncrypted(out,open,book -> book.sheet("Orders").freezeTopRow()
                .protect(edit).autoFilter()
                .header(Header.of("Order",16),Header.of("Warehouse",24))
                .row("ORD-001","North").row("ORD-002","South").row("ORD-003","North"));
        }
    }
}
