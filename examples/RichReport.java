import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.nio.file.*;

public class RichReport {
    public static void main(String[] args) throws IOException {
        Files.createDirectories(Paths.get("target"));
        try (OutputStream output=Files.newOutputStream(Paths.get("target/rich.xlsx"));
             XlsxWriter book=new XlsxWriter(output)) {
            book.property("Source", "Orders & Reports");
            XlsxWriter.Sheet sheet=book.sheet("Orders").hideGridLines().width(20,40).freeze(1,1);
            sheet.row("Reference", "Status");
            sheet.row(Cell.of("000123").attribute("background-color","#FFEEDD"),
                RichText.create().append("Status: ")
                    .append("Overdue", f -> f.bold().color("#CC0000").fontSize(14))
                    .append(" (review)", f -> f.italic().color("#0000FF")));
            sheet.ignoreErrors("A2:A1048576", IgnoredError.NUMBER_STORED_AS_TEXT);
        }
    }
}
