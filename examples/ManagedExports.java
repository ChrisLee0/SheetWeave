import io.github.chrislee0.sheetweave.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static io.github.chrislee0.sheetweave.SheetWeave.*;

/** The application owns the executor. A registration covers queued and running work. */
public final class ManagedExports {
    private final Executor executor;
    private final Set<AtomicBoolean> jobs = new HashSet<>();
    private boolean closing;

    public ManagedExports(Executor executor) { this.executor = executor; }
    public CompletableFuture<ExportStats> submit(Path path, Iterable<Integer> source) {
        CompletableFuture<ExportStats> result = new CompletableFuture<>();
        AtomicBoolean stopped = new AtomicBoolean();
        synchronized (this) {
            if (closing) throw new RejectedExecutionException("Shutting down");
            jobs.add(stopped);
        }
        try {
            executor.execute(() -> {
                try {
                    result.complete(workbook(pagedSheet("Data", 1000000, source,
                            field("ID", (Integer id) -> id).width(14)).freeze(0,1))
                            .cancellationCheck(() -> {
                                if (stopped.get() || result.isCancelled()) throw new CancellationException();
                            }).write(path));
                } catch (Exception error) {
                    result.completeExceptionally(error);
                } finally {
                    release(stopped);
                }
            });
        } catch (RuntimeException | Error error) {
            release(stopped);
            throw error;
        }
        return result;
    }

    private synchronized void release(AtomicBoolean job) {
        jobs.remove(job);
        notifyAll();
    }

    public synchronized boolean shutdown(long timeout, TimeUnit unit) throws InterruptedException {
        closing = true;
        jobs.forEach(job -> job.set(true));
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        while (!jobs.isEmpty()) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) return false;
            TimeUnit.NANOSECONDS.timedWait(this,remaining);
        }
        return true;
    }
}
