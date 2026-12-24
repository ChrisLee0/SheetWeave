import io.github.chrislee0.sheetweave.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/** The same API accepts an open Iterator or Iterable, including a database cursor. */
public final class StreamingStyleReport {
    static final Style BASE = style().font("Arial").fontSize(11).verticalCenter();
    static final Style HEADER = BASE.derive().bold().center().color("white")
        .background("#17365D").borderBottom("#10243E");
    static final Style AMOUNT = compose(style().decimal(2),style().right());
    static final Style ALERT = style().color("#AF2031").bold();

    static ExportStats write(Stream<Integer> rows, ExcelFormat format, OutputStream out,
                             Runnable check) throws IOException {
        List<Integer> months = Arrays.asList(1,2,3,4,5,6,7,8,9,10,11,12);
        return workbook(pagedSheet("Orders",1_000_000,rows,
            field("Order", (Integer n) -> n).width(14),
            fields(
                field("Region", (Integer n) -> n%2==0 ? "North" : "West").id("region"),
                field("Status", (Integer n) -> n%7==0 ? "Late" : "Ready").id("status")
                    .styleWhen(n -> n%7==0,ALERT)
            ).width("30mm"),
            fields(months, month -> field("M"+month, (Integer n) -> n%100+month))
                .style(AMOUNT).width(14))
            .headerStyle(HEADER).bodyStyle(BASE)
            .columnStyle(ids("region","status"),style().center())
            .freeze(1,1).filter(1))
            .format(format).cancellationCheck(check).write(out);
    }

    public static void main(String[] args) throws IOException {
        int count = args.length == 0 ? 1000 : Integer.parseInt(args[0]);
        ExcelFormat format = args.length < 2 ? ExcelFormat.XLSX : ExcelFormat.valueOf(args[1]);
        Path file = Paths.get("target","orders."+format.extension());
        try (Stream<Integer> rows = IntStream.range(0,count).boxed();
             OutputStream out = Files.newOutputStream(file)) {
            ExportStats stats = write(rows,format,out,() -> {});
            if (stats.rows!=count+stats.sheets || stats.cells!=15*stats.rows
                    || stats.sheets!=Math.max(1,(count+999999L)/1000000L))
                throw new AssertionError("Lost rows or unexpected page count");
            System.out.printf("%s sheets=%d rows=%d styles=%d bytes=%d ms=%d%n",
                format,stats.sheets,stats.rows,stats.styles,stats.bytes,stats.elapsedMillis);
        }
    }
}
