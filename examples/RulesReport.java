import static io.github.chrislee0.sheetweave.SheetWeave.*;
import io.github.chrislee0.sheetweave.Dropdown;
import java.nio.file.Paths;

public class RulesReport {
    public static void main(String[] args) throws Exception {
        workbook(sheet("Tasks", row("Enabled","Owner")).configure(s -> {
            s.dropdown("A2:A100",Dropdown.of("Yes","No"));
            s.dropdown("B2:B100",Dropdown.of("Alex","Sam").enabledWhen("$A2=\"Yes\""));
            s.conditionalFormat("B2:B100").when("$A2=\"No\"").background("#EEEEEE");
        })).write(Paths.get("target/rules.xlsx"));
    }
}
