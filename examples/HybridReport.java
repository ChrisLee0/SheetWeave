import io.github.chrislee0.sheetweave.*;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.IntStream;

/** Run with examples on the classpath. Use a small page size to inspect all boundaries. */
public final class HybridReport {
    public static void main(String[] args) throws IOException {
        CompiledTemplate cover = SheetWeave.create()
            .templateResource("hybrid/Summary.sw.xml")
            .stylesheet("th, td { border-color: #94A8BC; } th { font-weight: bold; background-color: #40454C; color: white; }")
            .compile();

        // In a service, fetch these summary values before opening the cursor.
        int count = 5;
        Map<String,Object> summary = new HashMap<>();
        summary.put("title", "January orders");
        summary.put("total", count);
        Iterable<Integer> orders = () -> IntStream.rangeClosed(1, count).iterator();
        Details<Integer> layout = Details.<Integer>create()
            .column("Order", 20, id -> "ORD-" + id)
            .column("Tracking", 18, id -> Cell.link("https://example.org/track/" + id, "Track"))
            .striped().borders("#94A8BC");

        SheetWeave.workbook(book -> {
            cover.appendTo(book, summary);
            book.details("Orders", layout, orders, 2,
                page -> page.freeze(1, 1).hideGridLines().autoFilter());
        }).writeTo(Paths.get("target/hybrid.xlsx"));
    }
}
