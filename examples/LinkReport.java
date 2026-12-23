import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.nio.file.*;

public final class LinkReport {
    public static void main(String[] args) throws IOException {
        Files.createDirectories(Paths.get("target"));
        for (ExcelFormat fmt:ExcelFormat.values()) {
            Path path=Paths.get("target","links."+fmt.extension());
            try (OutputStream out=Files.newOutputStream(path);
                 WorkbookWriter book=fmt.writer(out)) {
                WorkbookWriter.Sheet orders=book.sheet("Orders").freezeTopRow()
                    .header(Header.of("Order",16),Header.of("Quantity",14),Header.of("Unit price",16),
                        Header.of("Total",16),Header.of("Native link",24),Header.of("Formula link",24));
                for (int i=1;i<=3;i++) {
                    int row=i+1;
                    String url="https://example.org/orders/"+i;
                    orders.row("ORD-"+i,i,12.5,
                        Cell.formula("B"+row+"*C"+row,i*12.5).numberFormat("#,##0.00"),
                        Cell.nativeLink(url,"View order "+i),Cell.link(url,"View order "+i));
                }
                orders.row("Total",null,null,Cell.formula("SUM(D2:D4)",75).numberFormat("#,##0.00"));
                orders.row(Cell.nativeLink("#Info!A1","Instructions"));
                book.sheet("Info").width(65)
                    .row("The external links use fictional addresses at example.org.")
                    .row(Cell.nativeLink("#Orders!A1",RichText.create()
                        .append("Back to ",f->f.color("black")).append("Orders",f->f.bold())))
                    .row(Cell.link("#Orders!A1","Back to Orders"));
            }
        }
    }
}
