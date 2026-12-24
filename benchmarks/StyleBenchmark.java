import io.github.chrislee0.sheetweave.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import java.io.*;
import java.lang.management.ManagementFactory;
import java.util.stream.IntStream;

/** Keep this source compatible with 34a7c4b to make the comparison reproducible. */
public final class StyleBenchmark {
    static final Style BASE = style().font("Arial").fontSize(11).bold().color("#334455");
    static final Style MONEY = style().format("#,##0.00").right();
    static final Style ALERT = style().bold(false).color("#993333");
    static final Style COMBINED = BASE.derive(MONEY).derive(ALERT);
    static final OutputStream SINK = new OutputStream() {
        public void write(int b) {}
        public void write(byte[] data,int off,int len) {}
    };

    @SuppressWarnings("unchecked")
    static WorkbookExport job(int variant,int rows) {
        Field<Integer>[] fields = new Field[42];
        for (int i=0;i<fields.length;i++) {
            final int column=i;
            fields[i]=field("Col "+i,(Integer n) -> {
                int value=n+column;
                if (variant==0) return value;
                if (variant==1) return cell(value).style(COMBINED);
                return cell(value).style(BASE).style(MONEY).style(ALERT);
            });
            if (variant==0) fields[i].style(BASE).style(MONEY).style(ALERT);
        }
        Iterable<Integer> source=() -> IntStream.range(0,rows).iterator();
        return workbook(sheet("Data",dataTable(source,fields)));
    }

    public static void main(String[] args) throws IOException {
        com.sun.management.ThreadMXBean bean =
            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long thread=Thread.currentThread().getId();
        for (int j=0;j<3;j++) job(j,3000).write(SINK);
        for (int k=0;k<3;k++) for (int j=0;j<3;j++) {
            int variant=(k+j)%3, rows=10000;
            WorkbookExport export=job(variant,rows);
            long a=bean.getThreadAllocatedBytes(thread), t=System.nanoTime();
            ExportStats stats=export.write(SINK);
            long elapsed=(System.nanoTime()-t)/1000000;
            long allocated=bean.getThreadAllocatedBytes(thread)-a;
            System.out.printf("variant=%d ms=%d allocated/cell=%d styles=%d bytes=%d%n",
                variant,elapsed,allocated/(rows*42),stats.styles,stats.bytes);
        }
    }
}
