import io.github.chrislee0.sheetweave.*;
import java.nio.file.Paths;
import java.util.Arrays;

/** Change Required? to No, then try typing in Owner or Notes. */
public final class RulesReport {
    public static void main(String[] args) throws Exception {
        TemplateCache plan=TemplateCache.files(Paths.get("examples/rules/Report.sw.xml"),
            Paths.get("examples/rules/Report.scss"));
        for (ExcelFormat format:ExcelFormat.values()) {
            plan.render().bind("choices",Arrays.asList("Yes","No"))
                .bind("owners",Dropdown.of("Alex","Sam").error("Owner","Choose an owner only when required."))
                .writeTo(Paths.get("target","rules."+format.extension()));
        }
    }
}
