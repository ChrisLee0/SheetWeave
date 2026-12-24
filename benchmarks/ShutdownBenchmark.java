import io.github.chrislee0.sheetweave.ExportStats;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.sql.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static java.util.concurrent.TimeUnit.*;

/** Simulated driver. Hold next() until cancel(), then delay the reply by 50 ms. */
public final class ShutdownBenchmark {
    public static void main(String[] args) throws Exception {
        CountDownLatch blocked=new CountDownLatch(1), cancel=new CountDownLatch(1);
        AtomicBoolean closed=new AtomicBoolean();
        ResultSet result=(ResultSet)Proxy.newProxyInstance(ShutdownBenchmark.class.getClassLoader(),
            new Class<?>[]{ResultSet.class},(proxy,method,values) -> {
                switch (method.getName()) {
                    case "next":
                        blocked.countDown();
                        if (!cancel.await(10,SECONDS)) throw new AssertionError("Missing driver cancel");
                        MILLISECONDS.sleep(50);
                        throw new SQLException("Cancelled by driver");
                    case "close": closed.set(true); return null;
                    default: throw new AssertionError(method);
                }
            });
        PreparedStatement query=(PreparedStatement)Proxy.newProxyInstance(ShutdownBenchmark.class.getClassLoader(),
            new Class<?>[]{PreparedStatement.class},(proxy,method,values) -> {
                switch (method.getName()) {
                    case "executeQuery": return result;
                    case "cancel": cancel.countDown(); return null;
                    default: throw new AssertionError(method);
                }
            });
        ExecutorService workers=Executors.newSingleThreadExecutor();
        ExecutorService controls=Executors.newSingleThreadExecutor();
        ManagedExports jobs=new ManagedExports(workers);
        Path dir=Files.createTempDirectory(Paths.get("target"),"shutdown");
        try {
            Path path=dir.resolve("export.xlsx");
            CompletableFuture<ExportStats> running=jobs.submit(check -> JdbcStreamingReport.write(query,path,check));
            if (!blocked.await(10,SECONDS)) throw new AssertionError("No cursor read");
            CompletableFuture<ExportStats> queued=jobs.submit(check -> { throw new AssertionError("Queued job started"); });
            jobs.requestStop();
            if (jobs.shutdown(1,MILLISECONDS)) throw new AssertionError("Blocked job still active");
            long start=System.nanoTime();
            Future<?> unblock=controls.submit(() -> { query.cancel(); return null; });
            if (!jobs.shutdown(5,SECONDS)) throw new AssertionError("Shutdown timed out");
            unblock.get(5,SECONDS);
            if (!closed.get() || !queued.isCancelled() || dir.toFile().list().length!=0) throw new AssertionError();
            try { running.get(1,SECONDS); throw new AssertionError(); }
            catch (ExecutionException failure) {
                if (!(failure.getCause() instanceof SQLException)) throw failure;
            }
            try { jobs.submit(check -> null); throw new AssertionError("Admission open"); }
            catch (RejectedExecutionException expected) { /* closed */ }
            System.out.println("Simulated JDBC unblock to cleanup ms="+NANOSECONDS.toMillis(System.nanoTime()-start));
        } finally {
            cancel.countDown();
            controls.shutdown();
            workers.shutdown();
            workers.awaitTermination(10,SECONDS);
            Files.delete(dir);
        }
    }
}
