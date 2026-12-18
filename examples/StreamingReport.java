import io.github.chrislee0.sheetweave.XlsxWriter;
import java.io.*;
import java.nio.file.*;

/** Run with -Xmx32m. Replace the synthetic iterator with a database cursor. */
public class StreamingReport {
    public static void main(String[] args) throws IOException {
        Files.createDirectories(Paths.get("target"));
        try (OutputStream out = Files.newOutputStream(Paths.get("target/large.xlsx"));
             XlsxWriter book = new XlsxWriter(out)) {
            int page=0, count=0;
            XlsxWriter.Sheet sheet=null;
            java.util.PrimitiveIterator.OfInt ids=java.util.stream.IntStream.range(0, 1000001).iterator();
            while (ids.hasNext()) {
                if (count % 1000000 == 0) {
                    sheet=book.sheet("Data "+(++page)).width(16,30).freeze(1,2)
                        .title("Export",2).row("ID","Name");
                }
                int id=ids.nextInt();
                sheet.row(id,"Item & "+id);
                count++;
            }
            if (sheet==null) sheet=book.sheet("Data 1");
            sheet.row("Total",count);
        }
    }
}
