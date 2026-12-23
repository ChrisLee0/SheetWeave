import io.github.chrislee0.sheetweave.*;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.stream.IntStream;

/** Run with -Xmx32m. Replace the synthetic source with an open database cursor. */
public final class StreamingReport {
    public static void main(String[] args) throws IOException {
        ExcelFormat format = args.length == 0 ? ExcelFormat.XLSX : ExcelFormat.valueOf(args[0]);
        int count = args.length < 2 ? 1_000_001 : Integer.parseInt(args[1]);
        Iterable<Integer> ids = () -> IntStream.range(0, count).iterator();
        Details<Integer> layout = Details.<Integer>create()
            .column("ID", 16, id -> id).center()
            .column("Name", 30, id -> "Item & " + id)
            .headerColors("#40454C", "white").striped();

        SheetWeave.workbook(book -> {
            long written = book.details("Data", layout, ids);
            book.sheet("Summary").header("Metric", "Value").row("Total", written);
        }).writeTo(Paths.get("target", "large." + format.extension()));
    }
}
