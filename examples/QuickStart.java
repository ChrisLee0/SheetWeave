import io.github.chrislee0.sheetweave.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

public final class QuickStart {
    static final class Order {
        final String id;
        final LocalDate day;
        final BigDecimal amount;

        Order(String id, LocalDate day, String amount) {
            this.id = id;
            this.day = day;
            this.amount = new BigDecimal(amount);
        }
    }

    public static void main(String[] args) throws IOException {
        List<Order> orders = Arrays.asList(
            new Order("001", LocalDate.of(2026, 1, 5), "29.95"),
            new Order("002", LocalDate.of(2026, 1, 6), "10.00"));

        Details.<Order>create()
            .column("Order", 16, o -> o.id)
            .column("Date", 14, o -> o.day).date().center()
            .column("Amount", 16, o -> o.amount).decimal().right()
            .column("Tracking", 16, o -> Cell.link("https://example.org/track/" + o.id, "Track"))
            .headerColors("#40454C", "white").striped().borders("#94A8BC")
            .export("Orders", orders)
            .writeTo(Paths.get("target/orders.xlsx"));
    }
}
