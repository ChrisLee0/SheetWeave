import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;

public class FormatReport {
    public static void main(String[] args) throws IOException {
        Files.createDirectories(Paths.get("target"));
        try (OutputStream out = Files.newOutputStream(Paths.get("target/formats.xlsx"));
             XlsxWriter book = new XlsxWriter(out)) {
            book.sheet("Formats").width(20, 14, 18, 28, 18)
                .row("Amount", "Rate", "Date", "Timestamp", "Time")
                .row(Cell.of(new BigDecimal("-1234.567")).numberFormat("#,##0.00;[Red](#,##0.00);\"-\""),
                     Cell.of(0.125).numberFormat("0.00%"),
                     Cell.of(LocalDate.of(2026, 12, 18)).dateFormat("dd/mm/yyyy"),
                     Cell.of(LocalDateTime.parse("2026-12-18T09:30:45.123")).dateFormat("yyyy-mm-dd hh:mm:ss.000"),
                     Cell.of(LocalTime.parse("09:30:45.123")).dateFormat("hh:mm:ss.000"));
        }
    }
}
