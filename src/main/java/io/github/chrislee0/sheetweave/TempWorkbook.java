package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Completed compressed workbook owned by the caller until close. */
public final class TempWorkbook implements Closeable {
    private static final Logger LOG = Logger.getLogger(TempWorkbook.class.getName());
    private static final String PREFIX = "sheetweave-";
    static Path createFile(Path directory, ExcelFormat format) throws IOException {
        String suffix = "." + format.extension() + ".part";
        return directory == null ? Files.createTempFile(PREFIX, suffix)
            : Files.createTempFile(Files.createDirectories(directory), PREFIX, suffix);
    }
    private final Path path;
    private boolean closed;

    @FunctionalInterface
    public interface Generator {
        void generate(OutputStream output) throws IOException;
    }

    private TempWorkbook(Path path) { this.path = path; }

    /** Use a private staging directory. A null directory selects the JVM default. */
    public static TempWorkbook generate(Path directory, Generator generator) throws IOException {
        return generate(directory, ExcelFormat.XLSX, generator);
    }

    public static TempWorkbook generate(Path directory, ExcelFormat format, Generator generator) throws IOException {
        Objects.requireNonNull(generator);
        Path path = createFile(directory, format);
        TempWorkbook file = new TempWorkbook(path);
        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(path))) {
            generator.generate(out);
        } catch (IOException | RuntimeException | Error failure) {
            try { file.close(); }
            catch (IOException | RuntimeException cleanup) { failure.addSuppressed(cleanup); }
            if (failure instanceof UncheckedIOException) {
                IOException cause = ((UncheckedIOException) failure).getCause();
                for (Throwable t : failure.getSuppressed()) cause.addSuppressed(t);
                throw cause;
            }
            throw failure;
        }
        return file;
    }

    private void checkOpen() {
        if (closed) throw new IllegalStateException("Temporary workbook closed");
    }

    public long size() throws IOException {
        checkOpen();
        return Files.size(path);
    }

    /** Keep the destination open. Always close this handle even on transfer failure. */
    public void writeTo(OutputStream destination) throws IOException {
        checkOpen();
        Files.copy(path, Objects.requireNonNull(destination));
    }

    /** Publish a complete file from the same directory without copying its bytes. */
    void publish(Path destination) throws IOException {
        checkOpen();
        try {
            Files.move(path, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException | FileAlreadyExistsException unsupported) {
            Files.move(path, destination, StandardCopyOption.REPLACE_EXISTING);
        }
        closed = true;
    }

    static boolean remove(Path file) throws IOException {
        try { return Files.deleteIfExists(file); }
        catch (IOException | SecurityException e) {
            LOG.log(Level.WARNING, "Could not delete temporary workbook " + file, e);
            throw e;
        }
    }

    @Override public void close() throws IOException {
        if (!closed) {
            remove(path);
            closed = true;
        }
    }

    /** Startup recovery only. No process may be using this private directory during cleanup. */
    public static int cleanupBefore(Path directory, Instant cutoff) throws IOException {
        Objects.requireNonNull(cutoff);
        int count = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, PREFIX + "*.{xlsx,xlsb}.part")) {
            for (Path file : files) {
                if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                        && Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toInstant().isBefore(cutoff)
                        && remove(file)) count++;
            }
        }
        return count;
    }
}
