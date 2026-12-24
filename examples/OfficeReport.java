import io.github.chrislee0.sheetweave.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import java.nio.file.*;
import java.util.Arrays;

/** An XLSX review workbook with a two-row introduction on every tab. */
public final class OfficeReport {
    static final Style MONEY=style().decimal(2).right();
    static final Style LATE=style().background("#FFE6CE").color("#903800");
    static final Style HEADER=style().background("#17365D").color("white").verticalCenter();

    public static void main(String[] args) throws Exception {
        Files.createDirectories(Paths.get("target"));
        workbook(pagedSheet("Orders",3,Arrays.asList(1,2,3,4,5).iterator(),
            field("Order",(Integer n) -> "A-"+(100+n)).id("order"),
            field("Notes",(Integer n) -> n%2==0 ? "Waiting for the next delivery\nContact the supplier" : "Ready"),
            field("Net",(Integer n) -> n*125.25).id("net"),
            field("Tax",(Integer n) -> n*12.5).id("tax"),
            field("Total",(Integer n) -> n*137.75).id("total"))
            .striped("#EDF5FB","white")
            .rowStyleWhen(n -> n%2==0,LATE)
            .pageHeader(component("intro",ctx -> fragment(
                row(cell("Order review / "+ctx.page).span(2)).height(26)
                    .style(style().bold().fontSize(15).color("#17365D")),
                row(cell("Expand the amount columns for details.").span(2)))))
            .pageFooter(row("End of tab").style(style().italic()))
            .headerStyle(HEADER)
            .columns(1,1).width(13)
            .columns(2,2).width(30).wrap()
            .columns("net","tax","total").width(14).style(MONEY).end()
            .freezeHeader(1).autoFilter().autoHeight()
            .groupColumns(3,4,true).groupRows(4,5)
            .zoom(90).tabColor("#167C80").focus("B4"))
            .contentsSheet("Overview").compressionLevel(3).sampleMemoryLimitMB(0)
            .write(Paths.get("target/office.xlsx"));
    }
}
