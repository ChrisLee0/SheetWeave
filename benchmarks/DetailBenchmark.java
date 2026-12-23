import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.time.LocalDate;
import java.util.stream.IntStream;
import java.lang.management.ManagementFactory;

public final class DetailBenchmark {
    private static final LocalDate DAY = LocalDate.of(2026, 1, 1);
    private static final Details<Integer> LAYOUT = Details.<Integer>create()
        .column("Order", 16, i -> i).center()
        .column("Warehouse", 20, i -> i % 2 == 0 ? "North" : "South")
        .column("Ordered", 14, i -> DAY.plusDays(i%90)).center()
        .column("Delivery", 14, i -> DAY.plusDays(i%90+3)).center().format("yyyy-mm-dd")
        .column("Quantity", 14, i -> i % 9 + 1).center()
        .column("Unit price", 16, i -> 25).format("#,##0.00")
        .column("Amount", 16, i -> 25 * (i % 9 + 1)).format("#,##0.00")
        .column("Item", 20, i -> "Item & " + (i % 250))
        .backgrounds("#E6F3FF", "white").foregrounds("black", "black");

    private static class Counter extends OutputStream {
        long bytes;
        public void write(int b) { bytes++; }
        public void write(byte[] b, int start, int length) { bytes += length; }
    }
    public static void main(String[] args) throws IOException {
        ExcelFormat format = ExcelFormat.valueOf(args[0]);
        int count = Integer.parseInt(args[1]);
        com.sun.management.ThreadMXBean bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
        long thread=Thread.currentThread().getId();
        for (int iteration=0; iteration<=3; iteration++) {
            int size = iteration==0 ? 50000 : count;
            Counter out = new Counter();
            long alloc=bean.getThreadAllocatedBytes(thread);
            long start=System.nanoTime();
            try (WorkbookWriter book = format.writer(out)) {
                book.sheet("Orders").blocks(LAYOUT.rows(() -> IntStream.range(0,size).iterator()));
            }
            System.out.printf("%s rows=%d ms=%d bytes=%d allocated/row=%d%n",format,size,
                (System.nanoTime()-start)/1000000,out.bytes,(bean.getThreadAllocatedBytes(thread)-alloc)/size);
        }
    }
}
