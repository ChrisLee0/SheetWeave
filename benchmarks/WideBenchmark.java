import io.github.chrislee0.sheetweave.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import java.io.*;
import java.util.stream.IntStream;
import java.lang.management.ManagementFactory;

public class WideBenchmark {
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        int n = Integer.parseInt(args[0]);
        Field<Integer>[] cols = new Field[42];
        for (int i=0;i<cols.length;i++) {
            final int j=i;
            cols[i]=field(i==0 ? "Risk Score" : "Column "+i,(Integer x) -> x+j);
            if (args.length>1) cols[i].autoWidth(100,8,25);
            else if (i!=0) cols[i].width(12);
        }
        Iterable<Integer> source = () -> IntStream.range(0,n).iterator();
        ExportStats stats = workbook(pagedSheet("Report",1000000,source,cols).freeze(0,1))
            .columnProfiles(ColumnProfile.load("examples/global.ini"))
            .measure().cancellationCheck(() -> {})
            .write(new OutputStream() {
                public void write(int b) {}
                public void write(byte[] b, int off, int len) {}
            });
        if (stats.rows!=n+stats.sheets || stats.cells!=stats.rows*42 || stats.sheets!=(n+999999)/1000000)
            throw new AssertionError();
        long gc = ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(b -> b.getCollectionTime()).sum();
        System.out.printf("rows=%d sheets=%d bytes=%d styles=%d ms=%d gcMs=%d%n",
            n,stats.sheets,stats.bytes,stats.styles,stats.elapsedMillis,gc);
        stats.phases.forEach((phase, p) -> System.out.printf("%s ms=%d sampledHeap=%d samples=%d%n",
            phase,p.elapsedNanos/1000000,p.sampledPeakHeapBytes,p.samples));
    }
}
