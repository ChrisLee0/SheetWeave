import io.github.chrislee0.sheetweave.Style;
import static io.github.chrislee0.sheetweave.SheetWeave.style;

/** Shared across exports. Do not store a workbook, field or row here. */
public final class ReportStyles {
    private ReportStyles() {}

    public static final Style BASE = style().font("Arial").fontSize(11);
    public static final Style HEADER = BASE.derive().bold().center()
        .background("#17365D").color("#FFFFFF");
    public static final Style AMOUNT = BASE.right().format("#,##0.00");
    public static final Style HAN = BASE.font("Microsoft YaHei").fontSize("14px");
}
