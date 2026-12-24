import io.github.chrislee0.sheetweave.*;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.IntStream;

/** Run with -Xmx32m. Replace the synthetic source with an open database cursor. */
public final class StreamingReport {
    public static void main(String[] args) throws IOException {
        Map<String,String> grid = Collections.singletonMap("border-color", "#94A8BC");
        Map<String,String> heading = new HashMap<>(grid);
        heading.put("font-weight", "bold");
        ExcelFormat format = args.length == 0 ? ExcelFormat.XLSX : ExcelFormat.valueOf(args[0]);
        int count = args.length < 2 ? 1_000_001 : Integer.parseInt(args[1]);
        Iterable<Integer> ids = () -> IntStream.range(0, count).iterator();
        Details<Integer> layout = Details.<Integer>create()
            .column("ID", 16, id -> id).center()
            .column("Name", 30, id -> "Item & " + id)
            .headerColors("#40454C", "white").striped().borders("#94A8BC");

        SheetWeave.workbook(book -> {
            long written = book.details("Data", layout, ids);
            book.sheet("Summary")
                .header(heading, Header.of("Metric"), Header.of("Value"))
                .styledRow(grid, "Total", written);
        }).mode(args.length > 2 ? SheetWeave.Mode.valueOf(args[2]) : SheetWeave.Mode.STREAMING)
          .writeTo(Paths.get("target", "large." + format.extension()));
    }
}
