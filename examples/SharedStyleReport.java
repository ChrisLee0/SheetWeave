import io.github.chrislee0.sheetweave.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import java.nio.file.Paths;
import java.util.Arrays;

public class SharedStyleReport {
    public static void main(String[] args) throws Exception {
        workbook(sheet("Amounts", dataTable(Arrays.asList(120, 450),
            field("Order", (Integer n) -> "A" + n).width("32mm")
                .headerStyle(ReportStyles.HEADER).style(ReportStyles.BASE),
            field("Amount", (Integer n) -> n).width("120px")
                .headerStyle(ReportStyles.HEADER).style(ReportStyles.AMOUNT))))
            .write(Paths.get("target/amounts.xlsx"));

        RichText label = RichText.create().append("Owner  ",ReportStyles.BASE)
            .append("负责人",ReportStyles.HAN);
        workbook(sheet("People", row(cell("Team").style(ReportStyles.HEADER)), row(label))
            .widths(1,1,"24ch")).write(Paths.get("target/people.xlsb"));
    }
}
