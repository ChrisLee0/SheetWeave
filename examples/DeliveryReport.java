import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.IntStream;

/** Two sheets, one pass over the detail source. All demonstration data is fictional. */
public final class DeliveryReport {
    private static final TemplateCache REPORT = new TemplateCache(() -> SheetWeave.create()
            .componentResource("Summary", "delivery/Summary.sw.xml", "delivery/Report.scss")
            .componentResource("Details", "delivery/Details.sw.xml", "delivery/Report.scss")
            .templateResource("delivery/Report.sw.xml")
            .compile());

    public static CompiledTemplate compile() throws IOException {
        return REPORT.get();
    }

    // Only this small grouped result is materialized. A database can supply these counts directly.
    public static final class Warehouse {
        final String name;
        long onTime, delayed;
        public Warehouse(String name, long onTime, long delayed) {
            this.name = name;
            this.onTime = onTime;
            this.delayed = delayed;
        }
    }

    public static void write(CompiledTemplate plan, Iterable<Warehouse> summary,
                             Iterable<Map<String,Object>> details, ExcelFormat format,
                             OutputStream output) throws IOException {
        List<Map<String,Object>> warehouses = new ArrayList<>();
        long in = 0, out = 0;
        for (Warehouse warehouse : summary) {
            Map<String,Object> row = new HashMap<>();
            row.put("name", warehouse.name);
            row.put("onTime", warehouse.onTime);
            row.put("delayed", warehouse.delayed);
            warehouses.add(row);
            in = Math.addExact(in, warehouse.onTime);
            out = Math.addExact(out, warehouse.delayed);
        }
        Map<String,Object> total = new HashMap<>();
        total.put("onTime", in);
        total.put("delayed", out);
        plan.render().format(format).mode(SheetWeave.Mode.STREAMING)
            .bind("warehouses", warehouses)
            .bind("total", total)
            .bind("records", details)
            .writeTo(output);
    }

    private static final String[] WAREHOUSES = {"North", "South", "East", "West", "Central", "Harbor"};
    private static final String[] PRODUCTS = {"Desk Lamp", "Bookcase", "Chair", "Shelf"};
    private static final int[] CENTS = {2495, 7950, 4900, 1795};
    private static final LocalDate START = LocalDate.of(2026, 1, 1);

    private static Map<String,Object> example(int i) {
        int product = (i / WAREHOUSES.length) % PRODUCTS.length;
        int quantity = 1 + i % 5;
        boolean express = i % 2 == 0;
        LocalDate ordered = START.plusDays(i % 90);
        LocalDate expected = ordered.plusDays(express ? 2 : 5);
        LocalDate delivered = expected.plusDays((i + i / WAREHOUSES.length) % 4 - 2);
        Map<String,Object> v = new HashMap<>();
        v.put("id", 100001 + i);
        v.put("warehouse", WAREHOUSES[i % WAREHOUSES.length]);
        v.put("delivery", delivered.isAfter(expected) ? "Delayed" : "On Time");
        v.put("service", express ? "Express" : "Standard");
        v.put("expected", expected);
        v.put("transit", delivered.toEpochDay() - ordered.toEpochDay());
        v.put("product", PRODUCTS[product]);
        v.put("ordered", ordered);
        v.put("delivered", delivered);
        v.put("price", BigDecimal.valueOf(CENTS[product], 2));
        v.put("sku", "SKU-" + (1001 + product));
        v.put("carrier", i % 3 == 0 ? "Parcel A" : "Parcel B");
        v.put("tracking", "PKG-" + (100001 + i));
        v.put("quantity", quantity);
        v.put("amount", BigDecimal.valueOf(CENTS[product] * quantity, 2));
        v.put("packaging", product == 0 ? "Padded box" : "Carton");
        v.put("channel", i % 3 == 0 ? "Store" : "Online");
        v.put("notes", express ? "Front desk" : "Pickup point");
        return v;
    }

    public static void main(String[] args) throws IOException {
        int count = args.length < 2 ? 72 : Integer.parseInt(args[1]);
        if (count < 0 || count > 1048575) throw new IllegalArgumentException("Expected 0..1048575 detail rows");
        Map<String,Warehouse> grouped = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            Map<String,Object> row = example(i);
            Warehouse warehouse = grouped.computeIfAbsent((String)row.get("warehouse"), k -> new Warehouse(k, 0, 0));
            if ("On Time".equals(row.get("delivery"))) warehouse.onTime++;
            else warehouse.delayed++;
        }
        Iterable<Map<String,Object>> details = () -> IntStream.range(0, count).mapToObj(DeliveryReport::example).iterator();
        ExcelFormat format = args.length == 0 ? ExcelFormat.XLSX : ExcelFormat.valueOf(args[0]);
        Files.createDirectories(Paths.get("target"));
        try (OutputStream output = Files.newOutputStream(Paths.get("target/Delivery-Report." + format.extension()))) {
            write(compile(), grouped.values(), details, format, output);
        }
    }
}
