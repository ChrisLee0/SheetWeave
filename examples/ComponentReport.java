import io.github.chrislee0.sheetweave.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import java.nio.file.Paths;
import java.util.Arrays;

public class ComponentReport {
    static RowBlock heading(String name) {
        return row(cell(name).span(2).style(style().bold(true).background("#DCF5EF"))).height(26);
    }
    public static void main(String[] args) throws Exception {
        workbook(sheet("Details",
            heading("Owner report"),
            dataTable(Arrays.asList("Taylor", "Alex"),
                field("Owner\nName", String::toString).id("owner"),
                field("Length", String::length).right().width(12)),
            when(args.length > 0, () -> row("Draft"))).freezeHeader().autoFilter())
            .columnProfiles(ColumnProfile.load("examples/global.ini"))
            .write(Paths.get("target/components.xlsx"));
    }
}
