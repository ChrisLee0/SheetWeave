import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.IntStream;

/** Two sheets, one pass over the detail source. All demonstration data is fictional. */
public final class SlaReport {
    public static CompiledTemplate compile() throws IOException {
        return SheetWeave.create()
            .componentResource("Summary", "sla/Summary.sw.xml", "sla/Report.scss")
            .componentResource("Details", "sla/Details.sw.xml", "sla/Report.scss")
            .templateResource("sla/Report.sw.xml")
            .compile();
    }

    // Only this small grouped result is materialized. A database can supply these counts directly.
    public static final class Department {
        final String name;
        long inSla, outSla;
        public Department(String name, long inSla, long outSla) {
            this.name = name;
            this.inSla = inSla;
            this.outSla = outSla;
        }
    }

    public static void write(CompiledTemplate plan, Iterable<Department> summary,
                             Iterable<Map<String,Object>> details, ExcelFormat format,
                             OutputStream output) throws IOException {
        List<Map<String,Object>> departments = new ArrayList<>();
        long in = 0, out = 0;
        for (Department dept : summary) {
            Map<String,Object> row = new HashMap<>();
            row.put("name", dept.name);
            row.put("inSla", dept.inSla);
            row.put("outSla", dept.outSla);
            departments.add(row);
            in = Math.addExact(in, dept.inSla);
            out = Math.addExact(out, dept.outSla);
        }
        Map<String,Object> total = new HashMap<>();
        total.put("inSla", in);
        total.put("outSla", out);
        plan.render().format(format).mode(SheetWeave.Mode.STREAMING)
            .bind("departments", striped(departments))
            .bind("total", total)
            .bind("records", striped(details))
            .writeTo(output);
    }

    // Apply only the fill here. XML and SCSS keep control of alignment, data types and number formats.
    private static Iterable<Map<String,Object>> striped(Iterable<Map<String,Object>> source) {
        return () -> new Iterator<Map<String,Object>>() {
            private final Iterator<Map<String,Object>> rows = source.iterator();
            private int index;
            public boolean hasNext() { return rows.hasNext(); }
            public Map<String,Object> next() {
                String fill = (index++ % 2 == 0) ? "#E6F3FF" : "white";
                Map<String,Object> styled = new HashMap<>();
                rows.next().forEach((key, value) ->
                    styled.put(key, Cell.of(value).attribute("background-color", fill)));
                return styled;
            }
        };
    }

    // Reproducible sample. Production callers should query the summary before opening the detail cursor.
    private static final LocalDate AS_OF = LocalDate.of(2026, 12, 23);
    private static final String[] DEPTS = {"Digital Banking", "Payments", "Risk Analytics",
        "Customer Operations", "Cloud Infrastructure", "Data Engineering"};
    private static final String[] APPS = {"Mobile Banking", "Payment Gateway", "Risk Monitor",
        "Service Desk", "Cloud Console", "Data Warehouse"};
    private static final String[] OWNERS = {"Mei Chen", "Alex Wu", "Lina Zhou", "Jin Park", "Sam Lee", "Arun Rao"};
    private static final String[] LEVELS = {"Critical", "High", "Medium", "Low"};
    private static final int[] DAYS = {7, 15, 30, 60};
    private static final double[] SCORES = {9.4, 8.1, 5.6, 3.2};
    private static final String[] FINDINGS = {"Unsupported runtime version", "Missing operating system update",
        "Expired service certificate", "Outdated inventory agent"};
    private static final String[] ACTIONS = {"Upgrade to a supported runtime release", "Install the approved security update",
        "Renew the certificate and verify the service", "Update the agent during scheduled maintenance"};

    private static Map<String,Object> example(int i) {
        int dept = i % DEPTS.length;
        int level = (i + i / 6) % 4;
        int age = (i * 17 + i / 6 * 3 + 5) % 52;
        LocalDate first = AS_OF.minusDays(age);
        LocalDate due = first.plusDays(DAYS[level]);
        Map<String,Object> v = new HashMap<>();
        v.put("id", 100001 + i);
        v.put("dept", DEPTS[dept]);
        v.put("sla", due.isBefore(AS_OF) ? "Out SLA" : "In SLA");
        v.put("severity", LEVELS[level]);
        v.put("due", due);
        v.put("age", age);
        v.put("finding", FINDINGS[level]);
        v.put("first", first);
        v.put("last", AS_OF);
        v.put("score", SCORES[level]);
        v.put("appId", "BA00" + (101 + dept));
        v.put("app", APPS[dept]);
        v.put("host", "srv-" + (1001 + i));
        v.put("env", i % 5 == 0 ? "UAT" : "PROD");
        v.put("region", new String[]{"APAC", "EMEA", "AMER"}[i % 3]);
        v.put("owner", OWNERS[dept]);
        v.put("status", i % 3 == 0 ? "Open" : "In progress");
        v.put("action", ACTIONS[level]);
        return v;
    }

    public static void main(String[] args) throws IOException {
        int count = 72;
        Map<String,Department> grouped = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            Map<String,Object> row = example(i);
            Department dept = grouped.computeIfAbsent((String)row.get("dept"), k -> new Department(k, 0, 0));
            if ("In SLA".equals(row.get("sla"))) dept.inSla++;
            else dept.outSla++;
        }
        Iterable<Map<String,Object>> details = () -> IntStream.range(0, count).mapToObj(SlaReport::example).iterator();
        ExcelFormat format = args.length == 0 ? ExcelFormat.XLSX : ExcelFormat.valueOf(args[0]);
        Files.createDirectories(Paths.get("target"));
        try (OutputStream output = Files.newOutputStream(Paths.get("target/SLA-Report." + format.extension()))) {
            write(compile(), grouped.values(), details, format, output);
        }
    }
}
