import io.github.chrislee0.sheetweave.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import java.nio.file.*;
import java.util.Arrays;

/** Share an immutable theme across independent reports and customize one sheet. */
public final class ThemeReport {
    static final Theme COMPANY = theme()
        .body(style().font("Arial").fontSize(11))
        .header(style().background("#17365D").color("white").borderBottom("#10243E"))
        .role("title",style().fontSize(15).bold().color("#17365D"))
        .role("amount",style().right().decimal(2));

    static RowBlock title(String text) {
        return component("title", ctx -> {
            int width = Math.min(3,ctx.measure.availableColumns);
            return row(cell(text).span(width).role("title")).height(28);
        });
    }

    public static void main(String[] args) throws Exception {
        ColumnProfile profile = ColumnProfile.load("examples/report.ini");
        Files.createDirectories(Paths.get("target"));
        for (String name : Arrays.asList("design.xlsx","design-bin.xlsb")) {
            RowBlock orders = dataTable(Arrays.asList(1,2,3),
                field("Customer",(Integer n) -> "Customer "+n),
                field("Amount",(Integer n) -> n*12.5).role("amount"),
                field("Sequence",Integer::intValue).id("seq"),
                whenField(false, () -> field("Extra",Integer::intValue))
            ).named("orders");
            ExportStats stats = workbook(sheet("Sales",fragment(title("Quarterly sales"),orders)
                    .named("sales")).theme(theme().role("amount",style().color("#17573C"))).freeze(0,2))
                .theme(COMPANY).columnProfiles(profile).debug(System.out::println).measure()
                .write(Paths.get("target",name));
            stats.phases.forEach((phase,p) -> System.out.printf("%s %d ns, sampled heap %d bytes%n",
                phase,p.elapsedNanos,p.sampledPeakHeapBytes));
        }
    }
}
