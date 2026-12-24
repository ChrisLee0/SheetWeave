import io.github.chrislee0.sheetweave.*;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;

/** Supply a forward-only statement returning an ID and a name. Its owner sets timeouts and fetch size. */
public final class JdbcStreamingReport {
    private static final class FetchError extends RuntimeException {
        FetchError(SQLException e) { super(e); }
    }

    public static ExportStats write(PreparedStatement query, Path output, Runnable check)
            throws IOException, SQLException {
        check.run();
        try (ResultSet rs = query.executeQuery()) {
            Iterator<Object[]> rows = new Iterator<Object[]>() {
                boolean ready, ended;
                public boolean hasNext() {
                    if (!ready && !ended) {
                        check.run();
                        try { ready = rs.next(); }
                        catch (SQLException e) { throw new FetchError(e); }
                        ended = !ready;
                    }
                    return ready;
                }
                public Object[] next() {
                    if (!hasNext()) throw new NoSuchElementException();
                    ready = false;
                    try { return new Object[]{rs.getString(1),rs.getString(2)}; }
                    catch (SQLException e) { throw new FetchError(e); }
                }
            };
            return workbook(pagedSheet("Details",1_000_000,rows,
                field("ID",(Object[] r) -> r[0]).width(22),
                field("Name",(Object[] r) -> r[1]).width(36)).freeze(0,1))
                .cancellationCheck(check).write(output);
        } catch (FetchError failure) {
            SQLException sql=(SQLException)failure.getCause();
            for (Throwable cleanup:failure.getSuppressed()) sql.addSuppressed(cleanup);
            throw sql;
        }
    }
}
