import io.github.chrislee0.sheetweave.*;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import static io.github.chrislee0.sheetweave.SheetWeave.*;

/** A single-pass XLSX workload with no retained output. Run from the repository root. */
public final class MixedBenchmark {
    private static final Style ALERT=style().color("#AA0011");
    private static final Style MONEY=style().decimal(2).right();
    private static final String LONG=String.join("",java.util.Collections.nCopies(12,"订单更新 / status changed "));
    private static final LocalDate START=LocalDate.of(2024,1,1);

    @SuppressWarnings("unchecked")
    static void run(int rows,int level) throws Exception {
        Field<Integer>[] columns=new Field[42];
        columns[0]=field("ID",Integer::intValue).width(14);
        columns[1]=field("Description",(Integer n)-> n%20==0 ? LONG : "明细 / Order "+n).width(38);
        columns[2]=field("Date",(Integer n)-> START.plusDays(n%365)).date().width(16);
        columns[3]=field("Amount",(Integer n)-> (n%50000)/100d).style(MONEY).width(18);
        columns[4]=field("Rate",(Integer n)-> (n%100)/100d).percent().width(14);
        for (int i=5;i<columns.length;i++) {
            final int offset=i;
            columns[i]=field("Metric "+i,(Integer n)-> (n+offset)%3==0 ? null : n+offset).width(13);
        }
        AtomicInteger calls=new AtomicInteger();
        ExportStats stats=workbook(pagedSheet("Sales",1_000_000,IntStream.range(0,rows).iterator(),columns)
            .rowStyleWhen(n -> { calls.incrementAndGet(); return n%101==0; }, ALERT)
            .striped().freeze(1,1).filter(1))
            .compressionLevel(level).sampleMemoryLimitMB(0).measure().cancellationCheck(() -> {})
            .write(new OutputStream() {
                public void write(int b) {}
                public void write(byte[] data,int offset,int size) {}
            });
        if (calls.get()!=rows || stats.rows!=rows+stats.sheets || stats.cells!=42*stats.rows
                || stats.sheets!=Math.max(1,(rows+999999L)/1000000)) throw new AssertionError();
        System.out.printf("rows=%d columns=42 sheets=%d styles=%d level=%d bytes=%d ms=%d sampledHeap=%d%n",
            rows,stats.sheets,stats.styles,level,stats.bytes,stats.elapsedMillis,
            stats.phases.get("rows").sampledPeakHeapBytes);
    }

    public static void main(String[] args) throws Exception {
        int rows=Integer.parseInt(args[0]), level=Integer.parseInt(args[1]);
        int jobs=args.length<3 ? 1 : Integer.parseInt(args[2]);
        ExecutorService pool=Executors.newFixedThreadPool(jobs);
        try {
            java.util.List<Future<Void>> pending=new java.util.ArrayList<>();
            for (int i=0;i<jobs;i++) pending.add(pool.submit(() -> { run(rows,level); return null; }));
            for (Future<Void> task:pending) task.get();
        } finally { pool.shutdown(); }
    }
}
